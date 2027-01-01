package com.saip.blog.admin;

import static com.saip.blog.admin.AdminAccessTest.admin;
import static com.saip.blog.admin.AdminAccessTest.user;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.saip.blog.TestcontainersConfiguration;
import com.saip.blog.note.Category;
import com.saip.blog.note.CategoryService;
import com.saip.blog.note.NoteService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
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
class AdminCategoryTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	NoteService notes;

	@Autowired
	CategoryService categories;

	@Autowired
	EntityManager em;

	@Test
	void createsEmptyCategoryAndOffersItInEditor() throws Exception {
		mvc.perform(post("/admin/categories").with(admin()).with(csrf()).param("slug", "web-security").param("name", " 웹 보안 "))
			.andExpect(redirectedUrl("/admin/categories"))
			.andExpect(flash().attributeExists("message"));

		assertEquals(List.of("웹 보안"), names());
		mvc.perform(get("/admin/notes/new").with(admin()))
			.andExpect(content().string(containsString("<option value=\"web-security\">웹 보안</option>")));
	}

	@Test
	void rejectsBadOrDuplicateInput() throws Exception {
		categories.create("db", "DB");
		for (String[] in : new String[][] { { "한글", "새 이름" }, { "db", "새 이름" }, { "other", "db" }, { "other", " " } }) {
			mvc.perform(post("/admin/categories").with(admin()).with(csrf()).param("slug", in[0]).param("name", in[1]))
				.andExpect(flash().attributeExists("error"));
		}
		assertEquals(List.of("DB"), names());
	}

	@Test
	void renames() throws Exception {
		long id = categories.create("db", "DB").getId();
		mvc.perform(post("/admin/categories/" + id).with(admin()).with(csrf()).param("name", "데이터베이스"))
			.andExpect(flash().attributeExists("message"));
		assertEquals(List.of("데이터베이스"), names());
	}

	@Test
	void mergeMovesNotesWithoutTouchingUpdatedAt() throws Exception {
		notes.create("Flutter", "app", "앱 개발", "본문");
		notes.create("근무표", "project", "프로젝트", "본문");
		em.flush();
		em.clear();
		Instant before = notes.get("flutter").getUpdatedAt();
		long app = notes.get("flutter").getCategory().getId();
		long project = notes.get("근무표").getCategory().getId();

		mvc.perform(post("/admin/categories/" + app + "/merge").with(admin()).with(csrf()).param("into", "" + project))
			.andExpect(flash().attributeExists("message"));

		em.flush();
		em.clear();
		assertEquals(List.of("프로젝트"), names());
		assertEquals("project", notes.get("flutter").getCategory().getSlug());
		assertEquals(before, notes.get("flutter").getUpdatedAt());
		assertEquals(0, notes.revisions("flutter").size());
	}

	@Test
	void cannotMergeIntoItself() throws Exception {
		notes.create("JPA", "db", "DB", "본문");
		long id = notes.get("jpa").getCategory().getId();
		mvc.perform(post("/admin/categories/" + id + "/merge").with(admin()).with(csrf()).param("into", "" + id))
			.andExpect(flash().attributeExists("error"));
		assertEquals("db", notes.get("jpa").getCategory().getSlug());
	}

	@Test
	void deletesOnlyEmptyCategory() throws Exception {
		notes.create("JPA", "db", "DB", "본문");
		long used = notes.get("jpa").getCategory().getId();
		long empty = categories.create("empty", "빈 주제").getId();

		mvc.perform(post("/admin/categories/" + used + "/delete").with(admin()).with(csrf()))
			.andExpect(flash().attributeExists("error"));
		mvc.perform(post("/admin/categories/" + empty + "/delete").with(admin()).with(csrf()))
			.andExpect(flash().attributeExists("message"));
		assertEquals(List.of("DB"), names());
	}

	@Test
	void pageListsEmptyCategoriesAndIsLinkedFromAdmin() throws Exception {
		categories.create("empty", "빈 주제");
		mvc.perform(get("/admin/categories").with(admin()))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("empty · 0편")));
		mvc.perform(get("/admin").with(admin())).andExpect(content().string(containsString("href=\"/admin/categories\"")));
	}

	@Test
	void onlyAdminWithCsrfCanChange() throws Exception {
		mvc.perform(get("/admin/categories").with(user())).andExpect(status().isForbidden());
		mvc.perform(post("/admin/categories").with(user()).with(csrf()).param("slug", "x").param("name", "x"))
			.andExpect(status().isForbidden());
		mvc.perform(post("/admin/categories").with(admin()).param("slug", "x").param("name", "x"))
			.andExpect(status().isForbidden());
		assertTrue(names().isEmpty());
	}

	@Test
	void unknownCategoryIs404() throws Exception {
		mvc.perform(post("/admin/categories/999999").with(admin()).with(csrf()).param("name", "x")).andExpect(status().isNotFound());
	}

	private List<String> names() {
		return categories.all().stream().map(Category::getName).toList();
	}

}
