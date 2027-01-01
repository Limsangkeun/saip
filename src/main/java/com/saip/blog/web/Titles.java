package com.saip.blog.web;

import org.springframework.stereotype.Component;

/** "제목 — 부제" 꼴의 긴 제목을 화면에서 둘로 나눈다. 저장된 제목은 그대로다. 템플릿에서 {@code ${@titles.main(n.title)}}로 쓴다. */
@Component("titles")
class Titles {

	private static final String DASH = " — ";

	public String main(String title) {
		int i = title.indexOf(DASH);
		return i < 1 ? title : title.substring(0, i);
	}

	/** 부제가 없으면 null. */
	public String sub(String title) {
		int i = title.indexOf(DASH);
		return i < 1 ? null : title.substring(i + DASH.length());
	}

}
