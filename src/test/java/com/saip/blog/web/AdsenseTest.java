package com.saip.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saip.blog.TestcontainersConfiguration;
import com.saip.blog.note.NoteService;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 애드센스 게시자 ID가 있으면 자동 광고 스크립트와 ads.txt를 내보내고, 광고 페이지의 CSP는 애드센스가 지원하는 nonce 방식이다. */
@SpringBootTest(properties = "blog.adsense-client=ca-pub-0000000000000001")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdsenseTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	NoteService notes;

	/** 광고 페이지는 애드센스가 지원하는 nonce CSP를 쓰고, 실행되는 모든 스크립트에 같은 nonce가 붙는다(빠지면 그 스크립트가 막힌다). */
	@Test
	void adPagesUseNonceCspOnEveryScript() throws Exception {
		notes.create("광고 노트", "deploy", "배포", "본문");
		for (String path : List.of("/", "/notes/광고-노트")) {
			MockHttpServletResponse response = mvc.perform(get(path).with(oidcLogin()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse();
			String csp = response.getHeader("Content-Security-Policy");
			Matcher nonce = Pattern.compile("'nonce-([\\w-]+)'").matcher(csp);
			assertTrue(nonce.find(), csp);
			assertTrue(csp.contains("'strict-dynamic'"), csp);

			String html = response.getContentAsString();
			assertTrue(html.contains("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-0000000000000001"), html);
			Matcher script = Pattern.compile("<script\\b[^>]*>").matcher(html);
			while (script.find()) {
				String tag = script.group();
				assertTrue(tag.contains("application/ld+json") || tag.contains("nonce=\"" + nonce.group(1) + "\""), tag);
			}
		}
	}

	/** Cloudflare가 본문의 a@b를 가리면 되돌리는 스크립트가 nonce CSP에 막혀 [email protected]로 남는다. */
	@Test
	void notePageTurnsOffCloudflareEmailObfuscation() throws Exception {
		notes.create("워크플로", "deploy", "배포", "uses: actions/checkout@v4.example");
		String html = mvc.perform(get("/notes/워크플로")).andReturn().getResponse().getContentAsString();
		int body = html.indexOf("checkout@v4.example", html.indexOf("<div class=\"markdown\">"));
		int off = html.indexOf("<!--email_off-->");
		assertTrue(0 < off && off < body && body < html.indexOf("<!--/email_off-->"), html);
	}

	@Test
	void nonceChangesPerResponse() throws Exception {
		String first = mvc.perform(get("/")).andReturn().getResponse().getHeader("Content-Security-Policy");
		String second = mvc.perform(get("/")).andReturn().getResponse().getHeader("Content-Security-Policy");
		assertNotEquals(first, second);
	}

	/** 애드센스 정책: 게시자 콘텐츠가 없는 화면에는 광고를 싣지 않는다. */
	@Test
	void noAdsOnPagesWithoutContent() throws Exception {
		for (String path : List.of("/privacy", "/about", "/search?q=x", "/notes/none", "/admin")) {
			mvc.perform(get(path).with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(content().string(not(containsString("adsbygoogle"))))
				.andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));
		}
	}

	@Test
	void servesAdsTxt() throws Exception {
		mvc.perform(get("/ads.txt"))
			.andExpect(header().string("Content-Type", containsString("text/plain")))
			.andExpect(content().string("google.com, pub-0000000000000001, DIRECT, f08c47fec0942fa0\n"));
	}

}
