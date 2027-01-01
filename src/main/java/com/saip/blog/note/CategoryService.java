package com.saip.blog.note;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 주제 관리. slug는 API와 편집기가 주제를 찾는 열쇠라 만든 뒤에는 바꾸지 않고 이름만 바꾼다. */
@Service
@Transactional(readOnly = true)
public class CategoryService {

	private final CategoryRepository categories;

	private final NoteRepository notes;

	CategoryService(CategoryRepository categories, NoteRepository notes) {
		this.categories = categories;
		this.notes = notes;
	}

	/** 노트가 없는 주제까지 전부(공개 화면의 NoteService.tree()는 빈 주제를 숨긴다). */
	public List<Category> all() {
		return categories.findAllByOrderByName();
	}

	@Transactional
	public Category create(String slug, String name) {
		String cleanSlug = slug == null ? "" : slug.strip();
		if (!cleanSlug.matches("[a-z0-9]+(-[a-z0-9]+)*")) {
			throw new IllegalArgumentException("slug는 영문 소문자, 숫자, 하이픈만 쓸 수 있습니다 (예: web-security)");
		}
		if (categories.findBySlug(cleanSlug).isPresent()) {
			throw new IllegalArgumentException("이미 있는 slug입니다: " + cleanSlug);
		}
		return categories.save(new Category(cleanSlug, uniqueName(name, null)));
	}

	@Transactional
	public Category rename(long id, String name) {
		Category category = get(id);
		category.rename(uniqueName(name, id));
		return category;
	}

	/** from의 노트를 모두 into로 옮기고 from을 지운다. 글 내용은 그대로이므로 노트의 수정일과 버전은 건드리지 않는다. */
	@Transactional
	public void merge(long from, long into) {
		if (from == into) {
			throw new IllegalArgumentException("같은 주제로는 합칠 수 없습니다");
		}
		Category source = get(from);
		Category target = get(into);
		notes.moveAll(source, target);
		categories.deleteById(from);
	}

	/** 노트가 있는 주제는 지우지 않는다. 먼저 다른 주제와 합쳐야 한다. */
	@Transactional
	public void delete(long id) {
		if (!get(id).getNotes().isEmpty()) {
			throw new IllegalArgumentException("노트가 있는 주제는 삭제할 수 없습니다. 다른 주제로 합쳐 주세요");
		}
		categories.deleteById(id);
	}

	private Category get(long id) {
		return categories.findById(id).orElseThrow(() -> new NoteNotFoundException("category " + id));
	}

	private String uniqueName(String name, Long self) {
		String clean = name == null ? "" : name.strip();
		if (clean.isEmpty() || clean.length() > 50) {
			throw new IllegalArgumentException("주제 이름은 1~50자로 써 주세요");
		}
		if (all().stream().anyMatch(c -> !c.getId().equals(self) && c.getName().equalsIgnoreCase(clean))) {
			throw new IllegalArgumentException("이미 있는 주제 이름입니다: " + clean);
		}
		return clean;
	}

}
