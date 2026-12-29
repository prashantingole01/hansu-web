package com.hansucontrols.service.activity;

import com.hansucontrols.service.files.FileService;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What the current admin request is changing, filled in by the services as they work and written as one
 * admin_activity row when the request ends ({@link ActivityRecorder}). Each service method calls {@link #describe}
 * first, before any check that can fail, so a failed attempt still says what was tried; then {@link #changed} for each
 * field it changes. Outside an admin request (a test, a start-up job) every call does nothing.
 */
public final class Activity {

	public enum Action { ADD, CHANGE, DELETE }

	static final String DRAFT = Activity.class.getName() + ".draft";
	static final String REASON = Activity.class.getName() + ".reason";
	/** Each old or new value is cut to this, so a row stays small. */
	static final int MAX_VALUE = 300;

	private Activity() {
	}

	/** The action and what it is on; the name is the item's title or name, as the admin knows it. */
	public static void describe(Action action, String target, Long id, String name) {
		draft().ifPresent(d -> {
			d.action = action.name();
			d.target = target;
			d.targetId = id;
			d.targetName = name;
		});
	}

	/** The id of a newly added item, once it has one. */
	public static void identify(Long id) {
		draft().ifPresent(d -> d.targetId = id);
	}

	/** The item's name, once it is known (a delete knows it only after finding the item). */
	public static void name(String name) {
		draft().ifPresent(d -> d.targetName = name);
	}

	/** One field's old and new value (null when there was none, or is none now). Unchanged values are left out. */
	public static void changed(String field, Object oldValue, Object newValue) {
		String before = text(oldValue);
		String after = text(newValue);
		if (Objects.equals(before, after)) {
			return;
		}
		draft().ifPresent(d -> {
			Map<String, String> change = new LinkedHashMap<>();
			change.put("old", before);
			change.put("new", after);
			d.changes.put(field, change);
		});
	}

	/**
	 * Keeps a replaced or deleted photo or logo on disk until this action's row expires, so its "old" can still be
	 * opened. True when it is kept: the caller then mustn't delete it. False outside an admin request, and for files
	 * that aren't uploads (the site's own /logo.png): delete as before.
	 */
	public static boolean keepFile(String url) {
		if (!FileService.isManaged(url)) {
			return false;
		}
		Optional<Draft> d = draft();
		d.ifPresent(x -> x.keptFiles.add(url));
		return d.isPresent();
	}

	static Optional<Draft> draft() {
		RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
		return attributes == null
				? Optional.empty()
				: Optional.ofNullable((Draft) attributes.getAttribute(DRAFT, RequestAttributes.SCOPE_REQUEST));
	}

	/** A value as it goes in the row: lists joined with ", ", cut to MAX_VALUE characters. */
	static String text(Object value) {
		if (value == null) {
			return null;
		}
		String s = value instanceof Collection<?> c ? String.join(", ", c.stream().map(String::valueOf).toList()) : value.toString();
		return s.length() > MAX_VALUE ? s.substring(0, MAX_VALUE) + "…" : s;
	}

	/** What one request has said about itself so far. */
	static final class Draft {
		final String method;
		final String path;
		String action;
		String target;
		Long targetId;
		String targetName;
		final Map<String, Map<String, String>> changes = new LinkedHashMap<>();
		final Set<String> keptFiles = new LinkedHashSet<>();

		Draft(String method, String path) {
			this.method = method;
			this.path = path;
		}
	}
}
