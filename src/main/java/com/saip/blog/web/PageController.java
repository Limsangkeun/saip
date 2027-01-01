package com.saip.blog.web;

import static java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME;

import com.saip.blog.PageCsp;
import com.saip.blog.comment.CommentController;
import com.saip.blog.comment.CommentService;
import com.saip.blog.markdown.MarkdownRenderer;
import com.saip.blog.note.Category;
import com.saip.blog.note.Note;
import com.saip.blog.note.NoteNotFoundException;
import com.saip.blog.note.NoteService;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Controller
class PageController {

	private final NoteService notes;

	private final MarkdownRenderer markdown;

	private final CommentService comments;

	private final String adsenseClient;

	PageController(NoteService notes, MarkdownRenderer markdown, CommentService comments,
			@Value("${blog.adsense-client:}") String adsenseClient) {
		this.notes = notes;
		this.markdown = markdown;
		this.comments = comments;
		this.adsenseClient = adsenseClient;
	}

	@ModelAttribute("tree")
	List<Category> tree() {
		return notes.tree();
	}

	record ListedNote(Note note, String summary, MarkdownRenderer.Excerpt excerpt, int minutes) {
	}

	private List<ListedNote> withSummaries(List<Note> list) {
		return list.stream().map(n -> new ListedNote(n, markdown.summary(n.getBodyMd(), 120), null, markdown.minutes(n.getBodyMd())))
			.toList();
	}

	/** 홈의 "직접 만든 것" 카드. 그림이 없으면 image는 null. */
	record MadeThing(Note note, String summary, String image) {
	}

	@GetMapping("/")
	String home(Model model, HttpServletRequest request) {
		List<Note> recent = new ArrayList<>(notes.recent(9));
		// 크게 보여주는 세 편은 되도록 주제가 서로 다르게 고른다(첫 편은 항상 최신 글)
		Set<Long> topics = new HashSet<>();
		List<Note> big = recent.stream().filter(n -> topics.add(n.getCategory().getId())).limit(3).toList();
		if (big.size() == 3) {
			recent.removeAll(big);
			recent.addAll(0, big);
		}
		model.addAttribute("notes", withSummaries(recent));
		// 크게 보여주는 세 편의 코드 몇 줄(없으면 null)
		model.addAttribute("codes", recent.stream().limit(3).map(n -> n == recent.get(0) ? markdown.codePeek(n.getBodyMd(), 6, 36) : markdown.codePeek(n.getBodyMd(), 4, 48)).toList());
		model.addAttribute("made", notes.showcase().stream().map(n -> {
			String image = markdown.firstImage(n.getBodyMd());
			return new MadeThing(n, markdown.summary(n.getBodyMd(), 80), image == null ? n.getShowcaseImage() : image);
		}).toList());
		model.addAttribute("canonical", homeUrl());
		model.addAttribute("description", SITE_DESCRIPTION);
		showAds(model, request);
		return "home";
	}

	/** 모든 글, 최신순. 홈에는 최근 9편만 있다. */
	@GetMapping("/notes")
	String all(Model model) {
		model.addAttribute("notes", withSummaries(notes.recent(Integer.MAX_VALUE)));
		model.addAttribute("canonical", homeUrl() + "notes");
		model.addAttribute("description", "saip 학습 노트의 모든 글, 최신순.");
		return "all";
	}

	/** 주제 하나의 글 목록, 최신순. 글이 없는 주제는 사이드바에도 없으므로 404. */
	@GetMapping("/topics/{slug}")
	String topic(@PathVariable String slug, Model model) {
		Category topic = notes.tree()
			.stream()
			.filter(c -> c.getSlug().equals(slug))
			.findFirst()
			.orElseThrow(() -> new NoteNotFoundException(slug));
		model.addAttribute("topic", topic);
		model.addAttribute("notes",
				withSummaries(topic.getNotes().stream().sorted(Comparator.comparing(Note::getCreatedAt).reversed()).toList()));
		model.addAttribute("canonical", topicUrl(topic));
		model.addAttribute("description", "saip 학습 노트의 " + topic.getName() + " 글 모음.");
		return "topic";
	}

	@GetMapping("/notes/{slug}")
	String note(@PathVariable String slug, Model model, Authentication auth, HttpServletRequest request) {
		Note note = notes.get(slug);
		model.addAttribute("note", note);
		model.addAttribute("minutes", markdown.minutes(note.getBodyMd()));
		model.addAttribute("html", markdown.render(note.getBodyMd()));
		model.addAttribute("description", markdown.summary(note.getBodyMd(), 150));
		model.addAttribute("canonical", noteUrl(note));
		model.addAttribute("related", withSummaries(notes.related(note, 4)));
		model.addAttribute("comments", comments.forNote(note));
		// 템플릿이 수정·삭제 버튼을 보여줄지 정할 때 쓴다. 실제 권한 검사는 CommentService가 한다.
		model.addAttribute("viewerSub", auth != null && auth.getPrincipal() instanceof OidcUser u ? u.getSubject() : null);
		model.addAttribute("viewerIsAdmin", CommentController.isAdmin(auth));
		showAds(model, request);
		return "note";
	}

	/**
	 * 글이 있는 화면에만 광고를 싣는다. 애드센스 정책은 게시자 콘텐츠가 없는 화면(관리, 검색, 오류, 방침)의 광고를 금지한다. 템플릿은 adClient가 있을 때만 광고
	 * 스크립트를 넣는다.
	 */
	private void showAds(Model model, HttpServletRequest request) {
		if (!adsenseClient.isEmpty()) {
			model.addAttribute("adClient", adsenseClient);
			model.addAttribute("nonce", PageCsp.allowAds(request));
		}
	}

	@GetMapping("/about")
	String about(Model model) {
		model.addAttribute("canonical", homeUrl() + "about");
		model.addAttribute("description", "saip 블로그 소개와 연락처.");
		return "about";
	}

	/** 연락처는 소개 페이지에 있다. 흔히 쓰는 주소라 직접 치고 들어오는 사람을 그리로 보낸다. */
	@GetMapping("/contact")
	ResponseEntity<Void> contact() {
		return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY).location(URI.create("/about#contact")).build();
	}

	@GetMapping("/privacy")
	String privacy() {
		return "privacy";
	}

	@GetMapping("/search")
	String search(@RequestParam(defaultValue = "") String q, Model model) {
		model.addAttribute("q", q);
		List<ListedNote> found = q.isBlank() ? List.of()
				: notes.search(q)
					.stream()
					// 제목, 부제, 본문에 나온 글 순서. 그 안에서는 최신순(정렬이 안정적이라 원래 순서가 남는다)
					.sorted(Comparator.comparingInt(n -> {
						String word = q.strip().toLowerCase(Locale.ROOT);
						return new Titles().main(n.getTitle()).toLowerCase(Locale.ROOT).contains(word) ? 0
								: n.getTitle().toLowerCase(Locale.ROOT).contains(word) ? 1 : 2;
					}))
					.map(n -> new ListedNote(n, markdown.summary(n.getBodyMd(), 120), markdown.excerpt(n.getBodyMd(), q),
							markdown.minutes(n.getBodyMd())))
					.toList();
		model.addAttribute("notes", found);
		if (found.isEmpty()) {
			model.addAttribute("recent", withSummaries(notes.recent(5)));
		}
		return "search";
	}

	/** 검색 로봇용 노트 목록. 앱이 Caddy 뒤에 있어도 forward 헤더 덕분에 https://saip.nexus 주소가 나온다. */
	@GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
	@ResponseBody
	String sitemap() {
		List<Category> tree = notes.tree();
		String topics = tree.stream()
			.map(c -> "<url><loc>" + topicUrl(c) + "</loc></url>\n")
			.collect(Collectors.joining());
		String urls = tree
			.stream()
			.flatMap(c -> c.getNotes().stream())
			.map(n -> "<url><loc>" + noteUrl(n) + "</loc><lastmod>" + n.getUpdatedAt() + "</lastmod></url>\n")
			.collect(Collectors.joining());
		return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n" + "<url><loc>" + homeUrl()
				+ "</loc></url>\n<url><loc>" + homeUrl() + "about</loc></url>\n<url><loc>" + homeUrl() + "notes</loc></url>\n<url><loc>" + homeUrl()
				+ "privacy</loc></url>\n" + topics + urls + "</urlset>\n";
	}

	/** 네이버 서치어드바이저 등 피드 구독용. 최근 작성한 노트 20개. */
	@GetMapping(value = "/rss.xml", produces = "application/rss+xml;charset=UTF-8")
	@ResponseBody
	String rss() {
		String items = notes.recent(20)
			.stream()
			.map(n -> "<item><title>" + xml(n.getTitle()) + "</title><link>" + noteUrl(n) + "</link><guid>" + noteUrl(n)
					+ "</guid><pubDate>" + RFC_1123_DATE_TIME.format(n.getCreatedAt().atZone(SEOUL))
					+ "</pubDate><category>" + xml(n.getCategory().getName()) + "</category><description>"
					+ xml(markdown.summary(n.getBodyMd(), 150)) + "</description></item>\n")
			.collect(Collectors.joining());
		return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<rss version=\"2.0\"><channel>\n<title>saip · 학습 노트</title><link>"
				+ homeUrl() + "</link><description>" + SITE_DESCRIPTION + "</description><language>ko-KR</language>\n"
				+ items + "</channel></rss>\n";
	}

	/** 애드센스 판매자 선언. 게시자 ID가 없으면(개발·테스트) 404. */
	@GetMapping(value = "/ads.txt", produces = "text/plain;charset=UTF-8")
	@ResponseBody
	String adsTxt() {
		if (adsenseClient.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		return "google.com, " + adsenseClient.replaceFirst("^ca-", "") + ", DIRECT, f08c47fec0942fa0\n";
	}

	static final String SITE_DESCRIPTION = "Java·Spring, 배포와 운영, 웹 보안, AI 활용 개발을 직접 해 보며 정리한 학습 노트.";

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static String xml(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static String homeUrl() {
		return ServletUriComponentsBuilder.fromCurrentContextPath().path("/").toUriString();
	}

	/** 한글 슬러그를 퍼센트 인코딩한 절대 주소. 인코딩 결과에는 &amp;·&lt; 가 없어 XML에 그대로 넣어도 된다. */
	private static String noteUrl(Note note) {
		return ServletUriComponentsBuilder.fromCurrentContextPath()
			.path("/notes/{slug}")
			.buildAndExpand(note.getSlug())
			.encode()
			.toUriString();
	}

	private static String topicUrl(Category topic) {
		return ServletUriComponentsBuilder.fromCurrentContextPath()
			.path("/topics/{slug}")
			.buildAndExpand(topic.getSlug())
			.encode()
			.toUriString();
	}

	@ExceptionHandler(NoteNotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	String notFound(Model model) {
		// 예외 처리에는 @ModelAttribute가 적용되지 않아 사이드바 목록을 직접 넣는다
		model.addAttribute("tree", notes.tree());
		model.addAttribute("recent", withSummaries(notes.recent(5)));
		return "error/404";
	}

}
