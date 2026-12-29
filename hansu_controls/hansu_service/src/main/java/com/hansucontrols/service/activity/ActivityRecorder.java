package com.hansucontrols.service.activity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Writes one admin_activity row for each admin request that adds, changes or deletes something on the website (POST,
 * PUT, PATCH and DELETE under /api/admin, except file uploads: an upload changes nothing until the admin saves). The
 * row is written when the request has ended, so it knows how it ended: SUCCESS, or FAILURE with the reason the admin
 * was told. What the services said about the action ({@link Activity}) goes in it; when they never got that far, the
 * action and item come from the address (DELETE /api/admin/catalogues/12: delete catalogue 12).
 * <p>
 * Recording never gets in the admin's way: if writing the row fails, that is logged and the answer stands.
 */
@Component
public class ActivityRecorder implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(ActivityRecorder.class);
	private static final Set<String> CHANGES = Set.of("POST", "PUT", "PATCH", "DELETE");
	private static final Map<String, String> TARGETS = Map.of(
			"catalogues", "catalogue", "product-groups", "tab", "product-photos", "product", "company", "company");
	private static final int MAX_CHANGES = 4000;
	private static final JsonMapper JSON = JsonMapper.shared();

	// Absent in controller tests that don't ask for it: then nothing is recorded.
	private final ObjectProvider<ActivityStore> store;

	public ActivityRecorder(ObjectProvider<ActivityStore> store) {
		this.store = store;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (CHANGES.contains(request.getMethod())) {
			request.setAttribute(Activity.DRAFT, new Activity.Draft(request.getMethod(), request.getRequestURI()));
		}
		return true;
	}

	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
		if (!(request.getAttribute(Activity.DRAFT) instanceof Activity.Draft draft)) {
			return;
		}
		ActivityStore activity = store.getIfAvailable();
		if (activity == null) {
			return;
		}
		try {
			activity.record(row(draft, request, response.getStatus(), ex));
		} catch (RuntimeException e) {
			log.warn("Couldn't record the admin action {} {}: {}", draft.method, draft.path, e.toString());
		}
	}

	static AdminActivity row(Activity.Draft d, HttpServletRequest request, int status, Exception ex) {
		boolean ok = ex == null && status < 400;
		String[] parts = d.path.replaceFirst("^/api/admin/?", "").split("/");
		String action = d.action != null ? d.action : switch (d.method) {
			case "POST" -> "ADD";
			case "DELETE" -> "DELETE";
			default -> "CHANGE";
		};
		String target = d.target != null ? d.target : TARGETS.getOrDefault(parts[0], parts[0]);
		Long id = d.targetId != null ? d.targetId
				: parts.length > 1 && parts[1].matches("\\d{1,18}") ? Long.valueOf(parts[1]) : null;
		String user = request.getUserPrincipal() != null ? request.getUserPrincipal().getName() : "unknown";
		String reason = ok ? null
				: request.getAttribute(Activity.REASON) instanceof String told ? told
				: ex != null ? "unexpected error (" + ex.getClass().getSimpleName() + ")"
				: "answered " + status;
		String kept = ok && !d.keptFiles.isEmpty() ? String.join(" ", d.keptFiles) : null;
		return new AdminActivity(cut(user, 50), cut(request.getRemoteAddr(), 45), action, cut(target, 30), id,
				cut(d.targetName, 200), ok ? "SUCCESS" : "FAILURE", cut(reason, 500), changes(d.changes), cut(kept, 1000));
	}

	/** The changes as JSON, at most MAX_CHANGES characters: values are cut shorter if all of them together are too long. */
	static String changes(Map<String, Map<String, String>> changes) {
		if (changes.isEmpty()) {
			return null;
		}
		String json = JSON.writeValueAsString(changes);
		if (json.length() <= MAX_CHANGES) {
			return json;
		}
		Map<String, Map<String, String>> shorter = new LinkedHashMap<>();
		changes.forEach((field, change) -> {
			Map<String, String> c = new LinkedHashMap<>();
			change.forEach((k, v) -> c.put(k, cut(v, 100)));
			shorter.put(field, c);
		});
		json = JSON.writeValueAsString(shorter);
		return json.length() <= MAX_CHANGES ? json : "{\"note\":\"too many changes to keep\"}";
	}

	static String cut(String s, int max) {
		return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
