package com.saip.blog;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.security.web.header.HeaderWriter;

/**
 * 화면의 Content-Security-Policy. 평소에는 허용 도메인 목록(STRICT)을 쓰고, 광고를 싣는 페이지만 nonce 정책을 쓴다.
 *
 * <p>
 * 애드센스는 광고 도메인이 계속 바뀌어서 도메인 목록 방식 CSP를 지원하지 않고 nonce + strict-dynamic만 지원한다
 * (https://support.google.com/adsense/answer/16283098). 도메인 목록으로는 인라인 스크립트·eval·새 광고 도메인이 막혀 광고가 비거나 안 나온다.
 */
public class PageCsp implements HeaderWriter {

	/** 스크립트는 우리 사이트와 두 CDN(highlight.js, Mermaid), GA4만. 스타일 인라인은 Mermaid가 SVG에 &lt;style&gt;을 넣어서 허용한다. */
	static final String STRICT = "default-src 'self'; "
			+ "script-src 'self' https://cdnjs.cloudflare.com https://cdn.jsdelivr.net https://www.googletagmanager.com; "
			+ "style-src 'self' 'unsafe-inline' https://cdnjs.cloudflare.com; " + "img-src 'self' data: https:; "
			+ "connect-src 'self' https://cdn.jsdelivr.net https://*.google-analytics.com https://*.analytics.google.com "
			+ "https://*.googletagmanager.com; "
			+ "font-src 'self' data:; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

	private static final String ATTRIBUTE = PageCsp.class.getName() + ".nonce";

	private static final SecureRandom RANDOM = new SecureRandom();

	/** 이 요청의 응답을 nonce 정책으로 바꾼다. 돌려준 값을 페이지의 모든 실행 스크립트에 nonce로 붙여야 한다(없으면 그 스크립트는 막힌다). */
	public static String allowAds(HttpServletRequest request) {
		byte[] bytes = new byte[16];
		RANDOM.nextBytes(bytes);
		// URL용 문자만 쓴다: 템플릿이 +나 =를 이스케이프해도 헤더 값과 어긋나지 않게
		String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		request.setAttribute(ATTRIBUTE, nonce);
		return nonce;
	}

	@Override
	public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
		Object nonce = request.getAttribute(ATTRIBUTE);
		response.setHeader("Content-Security-Policy", nonce == null ? STRICT : ads((String) nonce));
	}

	/** nonce를 아는 브라우저는 'unsafe-inline'과 https: http:를 무시한다(옛 브라우저용). */
	private static String ads(String nonce) {
		return "script-src 'nonce-" + nonce + "' 'unsafe-inline' 'unsafe-eval' 'strict-dynamic' https: http:; "
				+ "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";
	}

}
