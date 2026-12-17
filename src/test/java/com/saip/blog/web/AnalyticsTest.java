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

/** GA4 측정 ID가 있으면 gtag를 싣고, CSP가 그 스크립트와 전송 주소를 허용한다. */
@SpringBootTest(properties = "blog.ga-id=G-TEST123")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AnalyticsTest {

	@Autowired
	MockMvc mvc;

	@Test
	void loadsGtagWithId() throws Exception {
		mvc.perform(get("/privacy"))
			.andExpect(content().string(
					containsString("<script async src=\"https://www.googletagmanager.com/gtag/js?id=G-TEST123\"></script>")))
			.andExpect(content().string(containsString("<script src=\"/js/ga.js\" data-id=\"G-TEST123\"></script>")))
			.andExpect(header().string("Content-Security-Policy", containsString("https://www.googletagmanager.com")))
			.andExpect(header().string("Content-Security-Policy", containsString("https://*.google-analytics.com")));
	}

}
