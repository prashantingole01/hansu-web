package com.hansucontrols.service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * One log line for each change made through the admin panel (decided 2026-12-28), saying what changed, by which admin
 * user, from which address:
 * {@code Admin change by hansuteam from 203.0.113.5: deleted catalogue 12 "Junction Boxes"}. If the admin password is
 * ever misused, the log shows what was done and when. The services call {@link #record} as they make a change; the line
 * is written once the change is saved (after the transaction commits), so a change that fails isn't logged.
 * <p>
 * Text the admin typed goes through {@link #quoted}: on one line and at most 100 characters, so it can't forge extra
 * log lines or flood the log.
 */
public final class AdminAudit {

	private static final Logger log = LoggerFactory.getLogger(AdminAudit.class);
	private static final int MAX_QUOTED = 100;

	private AdminAudit() {
	}

	/** Logs the change, once the current transaction commits (at once when there is none). */
	public static void record(String change) {
		String line = "Admin change by " + user() + " from " + address() + ": " + change;
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					log.info(line);
				}
			});
		} else {
			log.info(line);
		}
	}

	/** Text the admin typed, as it goes in the log: in quotes, on one line, cut to 100 characters. */
	public static String quoted(String text) {
		if (text == null) {
			return "\"\"";
		}
		String oneLine = text.replaceAll("[\\p{Cntrl}\\u0085\\u2028\\u2029]", " ");
		return "\"" + (oneLine.length() > MAX_QUOTED ? oneLine.substring(0, MAX_QUOTED) + "…" : oneLine) + "\"";
	}

	private static String user() {
		Authentication a = SecurityContextHolder.getContext().getAuthentication();
		return a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken
				? "unknown"
				: a.getName().replaceAll("[\\p{Cntrl}\\s]", "_");
	}

	/** The visitor's own address (behind Caddy too: server.forward-headers-strategy=native). */
	private static String address() {
		return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes s
				? s.getRequest().getRemoteAddr()
				: "unknown";
	}
}
