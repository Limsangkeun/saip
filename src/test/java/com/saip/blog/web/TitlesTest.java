package com.saip.blog.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TitlesTest {

	private final Titles titles = new Titles();

	@Test
	void splitsDashAndLongParentheses() {
		assertThat(titles.main("디스크가 찼다 — 로그 막는 법")).isEqualTo("디스크가 찼다");
		assertThat(titles.sub("디스크가 찼다 — 로그 막는 법")).isEqualTo("로그 막는 법");
		assertThat(titles.main("충돌 막는 법 (git worktree + compose)")).isEqualTo("충돌 막는 법");
		assertThat(titles.sub("충돌 막는 법 (git worktree + compose)")).isEqualTo("git worktree + compose");
	}

	@Test
	void keepsPlainTitles() {
		for (String t : new String[] { "Docker", "목록 (짧음)", "A-B", "— 시작" }) {
			assertThat(titles.main(t)).isEqualTo(t);
			assertThat(titles.sub(t)).isNull();
		}
	}

}
