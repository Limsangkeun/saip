package com.saip.blog.admin;

import com.saip.blog.note.Category;
import com.saip.blog.note.CategoryService;
import com.saip.blog.note.NoteNotFoundException;
import com.saip.blog.note.NoteService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 주제 관리 화면. 권한은 SecurityConfig의 /admin/** 규칙이 막는다. */
@Controller
@RequestMapping("/admin/categories")
class CategoryAdminController {

	private final CategoryService categories;

	private final NoteService notes;

	CategoryAdminController(CategoryService categories, NoteService notes) {
		this.categories = categories;
		this.notes = notes;
	}

	@ModelAttribute("tree")
	List<Category> tree() {
		return notes.tree();
	}

	@GetMapping
	String index(Model model) {
		model.addAttribute("categories", categories.all());
		return "admin/categories";
	}

	@PostMapping
	String create(@RequestParam String slug, @RequestParam String name, RedirectAttributes flash) {
		return run(flash, "주제를 만들었습니다. 노트를 넣으면 메뉴에 나타납니다.", () -> categories.create(slug, name));
	}

	@PostMapping("/{id}")
	String rename(@PathVariable long id, @RequestParam String name, RedirectAttributes flash) {
		return run(flash, "이름을 바꿨습니다.", () -> categories.rename(id, name));
	}

	@PostMapping("/{id}/merge")
	String merge(@PathVariable long id, @RequestParam long into, RedirectAttributes flash) {
		return run(flash, "주제를 합쳤습니다.", () -> categories.merge(id, into));
	}

	@PostMapping("/{id}/delete")
	String delete(@PathVariable long id, RedirectAttributes flash) {
		return run(flash, "주제를 삭제했습니다.", () -> categories.delete(id));
	}

	@ExceptionHandler(NoteNotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	String notFound() {
		return "error/404";
	}

	private static String run(RedirectAttributes flash, String done, Runnable action) {
		try {
			action.run();
			flash.addFlashAttribute("message", done);
		}
		catch (IllegalArgumentException e) {
			flash.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:/admin/categories";
	}

}
