package com.saip.blog.web;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** "제목 — 부제"나 "제목 (긴 덧붙임)" 꼴의 긴 제목을 화면에서 둘로 나눈다. 저장된 제목은 그대로다. 템플릿에서 {@code ${@titles.main(n.title)}}로 쓴다. */
@Component("titles")
class Titles {

	private static final Pattern DASH = Pattern.compile("(.+?) — (.+)");

	/** 짧은 괄호는 제목의 일부로 본다. */
	private static final Pattern PAREN = Pattern.compile("(.+?) \\(([^()]{12,})\\)");

	public String main(String title) {
		Matcher m = split(title);
		return m == null ? title : m.group(1);
	}

	/** 부제가 없으면 null. */
	public String sub(String title) {
		Matcher m = split(title);
		return m == null ? null : m.group(2);
	}

	private static Matcher split(String title) {
		for (Pattern p : new Pattern[] { DASH, PAREN }) {
			Matcher m = p.matcher(title);
			if (m.matches()) {
				return m;
			}
		}
		return null;
	}

}
