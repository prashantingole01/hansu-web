package com.hansucontrols.service.activity;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.Set;

/** For service tests: act as if inside an admin request, then read what the service said about its action. */
public final class ActivityDrafts {

	private ActivityDrafts() {
	}

	/** Starts an admin request (as the recorder does) and returns it. */
	public static MockHttpServletRequest start(String method, String path) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		request.setAttribute(Activity.DRAFT, new Activity.Draft(method, path));
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		return request;
	}

	public static void clear() {
		RequestContextHolder.resetRequestAttributes();
	}

	private static Activity.Draft draft() {
		return Activity.draft().orElseThrow(() -> new IllegalStateException("no admin request started"));
	}

	public static String action() { return draft().action; }
	public static String target() { return draft().target; }
	public static Long targetId() { return draft().targetId; }
	public static String targetName() { return draft().targetName; }
	public static Map<String, Map<String, String>> changes() { return draft().changes; }
	public static Set<String> keptFiles() { return draft().keptFiles; }
}
