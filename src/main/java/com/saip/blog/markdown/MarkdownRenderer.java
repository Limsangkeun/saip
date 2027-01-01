package com.saip.blog.markdown;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.gfm.alerts.AlertsExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.heading.anchor.HeadingAnchorExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Image;
import org.commonmark.node.Node;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.commonmark.renderer.text.TextContentRenderer;
import org.springframework.stereotype.Component;

/** 노트 마크다운을 HTML로 바꾼다. 원본 HTML은 이스케이프하고, 링크는 http/https/mailto 등만 허용한다. */
@Component
public class MarkdownRenderer {

	private static final List<Extension> EXTENSIONS = List.of(TablesExtension.create(),
			// 물결표 하나(9시~18시)는 취소선이 아니다
				StrikethroughExtension.builder().requireTwoTildes(true).build(), TaskListItemsExtension.create(), AutolinkExtension.create(),
			HeadingAnchorExtension.create(),
			AlertsExtension.builder()
				.addCustomType("NOTE", "참고")
				.addCustomType("TIP", "팁")
				.addCustomType("IMPORTANT", "중요")
				.addCustomType("WARNING", "주의")
				.addCustomType("CAUTION", "위험")
				.build());

	private final Parser parser = Parser.builder().extensions(EXTENSIONS).build();

	private final HtmlRenderer renderer = HtmlRenderer.builder().extensions(EXTENSIONS).escapeHtml(true)
		.sanitizeUrls(true)
		.build();

	private final TextContentRenderer text = TextContentRenderer.builder().extensions(EXTENSIONS).build();

	private static final Pattern LEFTOVER_BOLD = Pattern.compile("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*");

	public String render(String md) {
		return renderer.render(parse(md));
	}

	/**
	 * CommonMark는 닫는 **의 앞이 문장부호면 뒤에 공백이나 문장부호가 와야 닫힌 것으로 본다. 그래서
	 * "**머신러닝(기계 학습)**이다"처럼 조사를 붙여 쓰면 **가 글자로 남는다. 파싱 뒤 글자로 남은 **…**를
	 * 굵은 글씨로 바꾼다. 코드는 Text 노드가 아니므로 건드리지 않는다.
	 */
	private Node parse(String md) {
		Node doc = parser.parse(md);
		List<Text> texts = new ArrayList<>();
		doc.accept(new AbstractVisitor() {
			@Override
			public void visit(Text text) {
				if (text.getLiteral().contains("**")) {
					texts.add(text);
				}
			}
		});
		texts.forEach(MarkdownRenderer::fixBold);
		return doc;
	}

	private static void fixBold(Text text) {
		String s = text.getLiteral();
		Matcher m = LEFTOVER_BOLD.matcher(s);
		int last = 0;
		while (m.find()) {
			text.insertBefore(new Text(s.substring(last, m.start())));
			StrongEmphasis strong = new StrongEmphasis("**");
			strong.appendChild(new Text(m.group(1)));
			text.insertBefore(strong);
			last = m.end();
		}
		if (last > 0) {
			text.setLiteral(s.substring(last));
		}
	}

	/** 마크다운을 벗긴 한 줄 평문. 기본 렌더러는 인라인 코드에 따옴표를 붙이므로 먼저 글자로 바꾼다. */
	private String plain(String md) {
		Node doc = parse(md);
		List<Code> codes = new ArrayList<>();
		doc.accept(new AbstractVisitor() {
			@Override
			public void visit(Code code) {
				codes.add(code);
			}
		});
		for (Code code : codes) {
			code.insertBefore(new Text(code.getLiteral()));
			code.unlink();
		}
		return text.render(doc).replaceAll("\\s+", " ").strip();
	}

	/** 본문에 처음 나오는 이미지의 주소. 없으면 null. */
	public String firstImage(String md) {
		List<String> urls = new ArrayList<>();
		parser.parse(md).accept(new AbstractVisitor() {
			@Override
			public void visit(Image image) {
				urls.add(image.getDestination());
			}
		});
		return urls.isEmpty() ? null : urls.get(0);
	}

	/** 읽는 데 걸리는 대략의 분. 한글 1분 500자로 어림한다. */
	public int minutes(String md) {
		return Math.max(1, Math.round(plain(md).length() / 500f));
	}

	/**
	 * 홈 카드에 보여줄 코드 몇 줄. 이어진 lines줄 가운데 잘리지 않고(width자 이하) 내용이 가장 많은 곳을 고른다. 다이어그램, 빈 줄, import 줄은 뺀다.
	 * 코드가 없는 글이면 null.
	 */
	public String codePeek(String md, int lines, int width) {
		List<List<String>> windows = new ArrayList<>();
		parser.parse(md).accept(new AbstractVisitor() {
			@Override
			public void visit(FencedCodeBlock block) {
				// 언어가 없는 블록은 대개 실행 결과라 따로 떼어 놓으면 뜻을 알기 어렵다
				if (block.getInfo().isBlank() || block.getInfo().matches("(mermaid|text|plaintext).*")) {
					return;
				}
				List<String> code = block.getLiteral()
					.lines()
					.filter(l -> !l.isBlank() && !l.matches("(import|from|package|using) .*"))
					.toList();
				for (int i = 0; i == 0 && !code.isEmpty() || i + lines <= code.size(); i++) {
					windows.add(code.subList(i, Math.min(code.size(), i + lines)));
				}
			}
		});
		return windows.stream()
			.map(w -> String.join("\n", w).stripIndent())
			// 같은 점수면 글에서 먼저 나온 쪽
			.reduce((a, b) -> peekScore(b, width) > peekScore(a, width) ? b : a)
			.orElse(null);
	}

	private static int peekScore(String code, int width) {
		return code.lines().mapToInt(l -> {
			long wide = l.chars().filter(c -> c >= 0x1100).count(); // 한글은 영문 두 글자 폭
			return l.length() + wide <= width ? l.strip().length() : 0;
		}).sum();
	}

	/** 본문에서 검색어가 처음 나온 곳의 앞뒤. 평문이라 화면에서는 th:text로 출력한다. */
	public record Excerpt(String before, String match, String after) {
	}

	/** 검색어가 본문 평문에 없으면(제목만 일치, 마크다운 기호만 일치) null. */
	public Excerpt excerpt(String md, String q) {
		String plain = plain(md);
		Matcher m = Pattern.compile(Pattern.quote(q.strip()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(plain);
		if (q.isBlank() || !m.find()) {
			return null;
		}
		int from = Math.max(0, m.start() - 30);
		if (from > 0) { // 단어 중간에서 시작하지 않게 다음 어절로 옮긴다
			int space = plain.indexOf(' ', from);
			from = space >= 0 && space < m.start() ? space + 1 : from;
		}
		int to = Math.min(plain.length(), m.end() + 70);
		return new Excerpt((from > 0 ? "…" : "") + plain.substring(from, m.start()), m.group(),
				plain.substring(m.end(), to) + (to < plain.length() ? "…" : ""));
	}

	/**
	 * 검색 결과·공유 미리보기에 쓸 요약. 마크다운 문법을 벗긴 평문을 한 줄로 이어 max자 안에서 자른다. 앞쪽 1/3보다 뒤에 문장 끝이 있으면 거기서, 없으면
	 * 단어 경계에서 자르고 …를 붙인다.
	 */
	public String summary(String md, int max) {
		// "한눈에 보기" 같은 소제목과 "> [!NOTE]" 줄은 요약에 도움이 안 되므로 뺀다. 소제목뿐인 글은 그대로 쓴다.
		String body = md.replaceAll("(?m)^#{1,6}\\s.*$|^>\\s*\\[!\\w+\\]\\s*$", "").replaceAll("(?m)^>\\s?", "");
		String plain = plain(body.isBlank() ? md : body);
		if (plain.length() <= max) {
			return plain;
		}
		String cut = plain.substring(0, max);
		int sentence = Math.max(cut.lastIndexOf(". "), Math.max(cut.lastIndexOf("? "), cut.lastIndexOf("! ")));
		if (sentence >= max / 3) {
			return cut.substring(0, sentence + 1);
		}
		int space = cut.lastIndexOf(' ', max - 2);
		return (space >= max / 2 ? cut.substring(0, space) : cut.substring(0, max - 1)) + "…";
	}

}
