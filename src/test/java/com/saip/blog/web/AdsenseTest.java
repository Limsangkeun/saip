package com.saip.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.saip.blog.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** 애드센스 게시자 ID가 있으면 자동 광고 스크립트와 ads.txt를 내보내고, CSP가 광고 스크립트·iframe을 허용한다. */
@SpringBootTest(properties = "blog.adsense-client=ca-pub-0000000000000001")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdsenseTest {

	@Autowired
	MockMvc mvc;

	@Test
	void loadsAdsenseScript() throws Exception {
		mvc.perform(get("/privacy"))
			.andExpect(content().string(containsString(
					"<script async src=\"https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-0000000000000001\" crossorigin=\"anonymous\"></script>")))
			.andExpect(content().string(containsString("광고")))
			.andExpect(header().string("Content-Security-Policy", containsString("https://*.googlesyndication.com")))
			.andExpect(header().string("Content-Security-Policy", containsString("frame-src https://*.googlesyndication.com")));
	}

	@Test
	void servesAdsTxt() throws Exception {
		mvc.perform(get("/ads.txt"))
			.andExpect(header().string("Content-Type", containsString("text/plain")))
			.andExpect(content().string("google.com, pub-0000000000000001, DIRECT, f08c47fec0942fa0\n"));
	}

}
