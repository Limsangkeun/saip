package com.saip.blog.web;

import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 주제별 기호와 한 줄 소개. 주제는 관리 화면에서 늘어나므로, 여기 없는 주제는 공통 기호(etc)를 쓰고 소개 없이 보인다. 새 주제에 기호를 주려면 여기와
 * layout.html의 symbol, site.css의 .t-* 색에 한 줄씩 더한다.
 */
@Component("topics")
class Topics {

	private static final Map<String, String> INTROS = Map.of("security", "로그인, 업로드, 컨테이너 보안", "project", "근무표 앱, 이 블로그", "deploy",
			"Docker, HTTPS, 자동 배포, 백업", "quant", "자동매매 봇, 백테스트, 세금", "methodology", "Claude Code, MCP, LLM", "spring",
			"Spring Boot, 테스트, MySQL, PostgreSQL");

	/** symbol id이자 CSS 클래스. */
	public String icon(String slug) {
		return "t-" + (INTROS.containsKey(slug) ? slug : "etc");
	}

	/** 좁은 자리에 쓰는 이름: 끝의 괄호 설명을 뺀다. "백엔드 (Java·Spring·DB)" → "백엔드" */
	public String label(String name) {
		return name.replaceFirst("(?<=\\S)\\s*\\([^()]*\\)$", "");
	}

	/** 소개가 없는 주제면 null. */
	public String intro(String slug) {
		return INTROS.get(slug);
	}

}
