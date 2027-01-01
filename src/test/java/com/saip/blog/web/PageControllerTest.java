package com.saip.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saip.blog.TestcontainersConfiguration;
import com.saip.blog.note.NoteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PageControllerTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	NoteService notes;

	@Test
	void layoutLinksServedFavicon() throws Exception {
		mvc.perform(get("/")).andExpect(content().string(containsString("<link rel=\"icon\" href=\"/favicon.svg\"")));
		mvc.perform(get("/favicon.svg"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith("image/svg+xml"));
	}

	@Test
	void layoutRestoresSidebarStateBeforeRender() throws Exception {
		// head에서 동기로 실행해야 접힌 사이드바가 그려졌다 사라지는 깜빡임이 없다
		String html = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
		int script = html.indexOf("<script src=\"/js/side.js\"></script>");
		org.junit.jupiter.api.Assertions.assertTrue(script > 0 && script < html.indexOf("</head>"), "side.js가 head 안에 있어야 한다");
		mvc.perform(get("/js/side.js")).andExpect(status().isOk());
	}

	@Test
	void homeShowsTreeAndRecent() throws Exception {
		notes.create("Docker", "deploy", "배포", "# hi");

		mvc.perform(get("/"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("배포")))
			.andExpect(content().string(containsString("Docker")));
	}

	@Test
	void homeShowsOnlyCheckedNotesAsMade() throws Exception {
		// 제목이나 주제와 상관없이 표시로 고른 글만 나온다
		notes.create("가계부 앱", "app", "앱 개발", "영수증을 읽는다.\n\n![화면](/images/a.png)");
		notes.create("표시 안 한 프로젝트: 설명", "project", "프로젝트", "본문");
		mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("직접 만든 것"))));

		notes.showcase("가계부-앱", true);

		String html = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
		String made = html.substring(html.indexOf("id=\"made\""), html.indexOf("</section>", html.indexOf("id=\"made\"")));
		org.assertj.core.api.Assertions.assertThat(made)
			.contains("가계부 앱", "src=\"/images/a.png\"")
			.doesNotContain("표시 안 한");
	}

	@Test
	void contactGoesToAbout() throws Exception {
		mvc.perform(get("/contact"))
			.andExpect(status().isMovedPermanently())
			.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/about#contact"));
		mvc.perform(get("/about")).andExpect(content().string(containsString("id=\"contact\"")));
	}

	@Test
	void notePageRendersMarkdown() throws Exception {
		notes.create("Docker", "deploy", "배포", "|a|b|\n|-|-|\n|1|2|");

		mvc.perform(get("/notes/docker"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("<table>")));
	}

	@Test
	void koreanSlugWorks() throws Exception {
		notes.create("멀티스테이지 빌드", "deploy", "배포", "본문");

		mvc.perform(get("/notes/{slug}", "멀티스테이지-빌드")).andExpect(status().isOk());
	}

	@Test
	void missingNoteIs404() throws Exception {
		mvc.perform(get("/notes/nope")).andExpect(status().isNotFound());
	}

	@Test
	void notePageHasDescriptionAndCanonical() throws Exception {
		notes.create("멀티스테이지 빌드", "deploy", "배포", "# 제목\n\n**빌드**와 실행 단계를 나눈다.");

		mvc.perform(get("/notes/{slug}", "멀티스테이지-빌드"))
			.andExpect(content().string(containsString("<meta name=\"description\" content=\"빌드와 실행 단계를 나눈다.\">")))
			.andExpect(content().string(containsString("<meta property=\"og:title\" content=\"멀티스테이지 빌드\">")))
			.andExpect(content().string(containsString(
					"<link rel=\"canonical\" href=\"http://localhost/notes/%EB%A9%80%ED%8B%B0%EC%8A%A4%ED%85%8C%EC%9D%B4%EC%A7%80-%EB%B9%8C%EB%93%9C\">")));
	}

	@Test
	void sitemapListsNotes() throws Exception {
		notes.create("멀티스테이지 빌드", "deploy", "배포", "본문");

		mvc.perform(get("/sitemap.xml"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith("application/xml"))
			.andExpect(content().string(containsString(
					"<loc>http://localhost/notes/%EB%A9%80%ED%8B%B0%EC%8A%A4%ED%85%8C%EC%9D%B4%EC%A7%80-%EB%B9%8C%EB%93%9C</loc>")))
			.andExpect(content().string(containsString("<lastmod>")));
	}

	@Test
	void sitemapListsHome() throws Exception {
		mvc.perform(get("/sitemap.xml")).andExpect(content().string(containsString("<loc>http://localhost/</loc>")));
	}

	@Test
	void homeHasDescriptionAndRssLink() throws Exception {
		mvc.perform(get("/"))
			.andExpect(content().string(containsString("<meta name=\"description\" content=\"")))
			.andExpect(content().string(containsString("<meta property=\"og:type\" content=\"website\">")))
			.andExpect(content().string(containsString("<link rel=\"canonical\" href=\"http://localhost/\">")))
			.andExpect(content().string(
					containsString("<link rel=\"alternate\" type=\"application/rss+xml\" title=\"saip\" href=\"/rss.xml\">")));
	}

	@Test
	void rssListsNotesEscaped() throws Exception {
		notes.create("A & B <C>", "deploy", "배포", "본문이다.");

		mvc.perform(get("/rss.xml"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith("application/rss+xml"))
			.andExpect(content().string(containsString("<title>A &amp; B &lt;C&gt;</title>")))
			.andExpect(content().string(containsString("<description>본문이다.</description>")))
			.andExpect(content().string(containsString("<pubDate>")));
	}

	@Test
	void notePageHasJsonLd() throws Exception {
		notes.create("Docker", "deploy", "배포", "본문");

		mvc.perform(get("/notes/docker"))
			.andExpect(content().string(containsString("<script type=\"application/ld+json\">")))
			.andExpect(content().string(containsString("\"headline\":\"Docker\"")))
			.andExpect(content().string(containsString("\"datePublished\":")));
	}

	@Test
	void sidebarOpensOnlyCurrentCategory() throws Exception {
		notes.create("Docker", "deploy", "배포", "본문");
		notes.create("JPA", "db", "DB", "본문");

		String html = mvc.perform(get("/notes/docker")).andReturn().getResponse().getContentAsString();
		org.junit.jupiter.api.Assertions.assertTrue(html.matches("(?s).*<details open=\"open\">\\s*<summary[^>]*>(?:(?!</summary>).)*>배포</span>.*"), html);
		org.junit.jupiter.api.Assertions.assertTrue(html.matches("(?s).*<details>\\s*<summary[^>]*>(?:(?!</summary>).)*>DB</span>.*"), html);
	}

	@Test
	void privacyPageIsLinkedFromFooter() throws Exception {
		mvc.perform(get("/privacy"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("개인정보 보호책임자")));
		mvc.perform(get("/")).andExpect(content().string(containsString("<a href=\"/privacy\">개인정보처리방침</a>")));
	}

	@Test
	void homeShowsSummaries() throws Exception {
		notes.create("Docker", "deploy", "배포", "## 한눈에 보기\n\n이미지와 컨테이너의 차이.");
		mvc.perform(get("/")).andExpect(content().string(containsString("<p class=\"summary\">이미지와 컨테이너의 차이.</p>")));
	}

	@Test
	void notePageLinksRelatedNotesSameCategoryFirst() throws Exception {
		notes.create("JPA", "db", "DB", "본문");
		notes.create("Docker", "deploy", "배포", "본문");
		notes.create("Caddy", "deploy", "배포", "본문");

		String html = mvc.perform(get("/notes/docker")).andReturn().getResponse().getContentAsString();
		String related = html.substring(html.indexOf("이어서 읽기"), html.indexOf("id=\"comments\""));
		org.junit.jupiter.api.Assertions.assertTrue(related.contains("/notes/caddy"), related);
		org.junit.jupiter.api.Assertions.assertTrue(related.indexOf("/notes/caddy") < related.indexOf("/notes/jpa"), related);
		org.junit.jupiter.api.Assertions.assertFalse(related.contains("/notes/docker"), related);
	}

	@Test
	void aboutPageIsLinkedFromFooterAndSitemap() throws Exception {
		mvc.perform(get("/about")).andExpect(status().isOk()).andExpect(content().string(containsString("다루는 주제")));
		mvc.perform(get("/")).andExpect(content().string(containsString("<a href=\"/about\">소개·문의</a>")));
		mvc.perform(get("/sitemap.xml")).andExpect(content().string(containsString("<loc>http://localhost/about</loc>")));
	}

	@Test
	void noAnalyticsWithoutGaId() throws Exception {
		mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("googletagmanager"))));
	}

	@Test
	void noAdsWithoutAdsenseClient() throws Exception {
		mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("adsbygoogle"))));
		mvc.perform(get("/ads.txt")).andExpect(status().isNotFound());
	}

	@Test
	void robotsPointsToSitemap() throws Exception {
		mvc.perform(get("/robots.txt"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Sitemap: https://saip.nexus/sitemap.xml")));
	}

	@Test
	void searchFinds() throws Exception {
		notes.create("Docker Compose", "deploy", "배포", "compose 사용법");

		mvc.perform(get("/search").param("q", "compose"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Docker Compose")));
	}

	@Test
	void topicPageListsOnlyItsNotes() throws Exception {
		notes.create("Docker — 로그 막는 법", "deploy", "배포", "본문");
		notes.create("JPA", "db", "DB", "본문");

		String html = mvc.perform(get("/topics/deploy")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		String main = html.substring(html.indexOf("<main"), html.indexOf("</main>"));
		org.junit.jupiter.api.Assertions.assertTrue(main.contains(">Docker</a>") && main.contains(">로그 막는 법</p>"), main);
		org.junit.jupiter.api.Assertions.assertFalse(main.contains("JPA"), main);
		mvc.perform(get("/topics/none")).andExpect(status().isNotFound());
		mvc.perform(get("/sitemap.xml")).andExpect(content().string(containsString("<loc>http://localhost/topics/deploy</loc>")));
	}

	/** 화면에서는 제목과 부제로 나누지만 title·og:title·JSON-LD에는 원래 제목이 그대로 남는다. */
	@Test
	void dashTitleIsSplitOnlyOnScreen() throws Exception {
		notes.create("디스크가 찼다 — 로그 막는 법", "deploy", "배포", "본문");

		mvc.perform(get("/notes/{slug}", notes.recent(1).get(0).getSlug()))
			.andExpect(content().string(containsString("<h1>디스크가 찼다 <span class=\"h1-sub\">로그 막는 법</span></h1>")))
			.andExpect(content().string(containsString("<title>디스크가 찼다 — 로그 막는 법 · saip</title>")))
			.andExpect(content().string(containsString("\"headline\":\"디스크가 찼다 — 로그 막는 법\"")));
	}

	@Test
	void fontsAreCached() throws Exception {
		mvc.perform(get("/fonts/pretendard-1.3.9/pretendard.css"))
			.andExpect(status().isOk())
			.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
				.string("Cache-Control", containsString("immutable")));
	}

	@Test
	void allNotesPageListsEverything() throws Exception {
		for (int i = 0; i < 22; i++) {
			notes.create("글 " + i, "deploy", "배포", "본문");
		}
		String html = mvc.perform(get("/notes")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		org.junit.jupiter.api.Assertions.assertEquals(22, html.split("class=\"post-title\"", -1).length - 1);
		mvc.perform(get("/")).andExpect(content().string(containsString("href=\"/notes\"")));
	}

	@Test
	void searchHighlightsMatchEscaped() throws Exception {
		notes.create("Compose", "deploy", "배포", "앞 문장 `<b>` 그리고 Docker 뒤 문장");
		mvc.perform(get("/search").param("q", "docker"))
			.andExpect(content().string(containsString("앞 문장 &lt;b&gt; 그리고 <mark>Docker</mark> 뒤 문장")));
	}

	@Test
	void emptySearchAndMissingNoteOfferRecentNotes() throws Exception {
		notes.create("Docker", "deploy", "배포", "본문");
		for (String path : java.util.List.of("/search?q=zzz", "/notes/nope")) {
			mvc.perform(get(path)).andExpect(content().string(containsString("class=\"post-title\" href=\"/notes/docker\"")));
		}
	}

	@Test
	void homeLeadShowsFirstCodeEscaped() throws Exception {
		notes.create("Compose", "deploy", "배포 (Docker)", "```mermaid\nflowchart LR\n```\n\n```sh\ndocker run <image>\n```");
		mvc.perform(get("/"))
			.andExpect(content().string(containsString("aria-hidden=\"true\">docker run &lt;image&gt;</code>")))
			.andExpect(content().string(containsString("title=\"배포 (Docker)\">배포</span>")));
	}

	@Test
	void aboutTopicsFollowCategories() throws Exception {
		mvc.perform(get("/about")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("/topics/brand-new"))));
		var note = notes.create("첫 글", "brand-new", "새 주제", "본문");
		mvc.perform(get("/about")).andExpect(content().string(containsString("/topics/brand-new")));
		notes.delete(note.getSlug());
		mvc.perform(get("/about")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("/topics/brand-new"))));
	}

	@Test
	void searchPutsTitleMatchesFirst() throws Exception {
		notes.create("고래 이야기", "deploy", "배포", "본문");
		notes.create("다른 제목", "deploy", "배포", "본문에 고래가 나온다");
		String html = mvc.perform(get("/search").param("q", "고래")).andReturn().getResponse().getContentAsString();
		String list = html.substring(html.indexOf("class=\"posts\""));
		org.junit.jupiter.api.Assertions.assertTrue(list.indexOf("고래 이야기") < list.indexOf("다른 제목"));
	}

}
