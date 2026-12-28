package com.example.store.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Wrong admin passwords, counted per internet address: {@link #MAX_FAILURES} within {@link #WINDOW} block the address
 * from admin sign-in for {@link #LOCK}; a right password clears its count. Spring Security reports every sign-in
 * (the listeners below); {@link SignInLockoutFilter} refuses blocked addresses before their password is checked.
 * Counts live in memory, so a restart clears them.
 */
public class SignInLockout {

	static final int MAX_FAILURES = 5;
	static final Duration WINDOW = Duration.ofMinutes(15);
	static final Duration LOCK = Duration.ofMinutes(15);
	/** Addresses tracked at once; beyond this the stalest are forgotten, so a flood can't fill the memory. */
	static final int MAX_ADDRESSES = 10_000;

	private static final Logger log = LoggerFactory.getLogger(SignInLockout.class);

	private final Clock clock;
	private final Map<String, Entry> entries = new HashMap<>(); // guarded by this
	private Instant lastBlock; // guarded by this; null until an address is blocked

	private static final class Entry {
		final Deque<Instant> failures = new ArrayDeque<>();
		Instant lockedUntil; // null when not blocked
		Instant lastSeen;
	}

	public SignInLockout(Clock clock) {
		this.clock = clock;
	}

	/** How much longer the address is blocked; empty when it may sign in. */
	public synchronized Optional<Duration> remainingLock(String address) {
		Entry e = entries.get(address);
		if (e == null || e.lockedUntil == null) {
			return Optional.empty();
		}
		Instant now = clock.instant();
		if (!now.isBefore(e.lockedUntil)) {
			e.lockedUntil = null;
			return Optional.empty();
		}
		return Optional.of(Duration.between(now, e.lockedUntil));
	}

	/** A wrong password from the address; the last one allowed blocks it. */
	public synchronized void failed(String address) {
		Instant now = clock.instant();
		Entry e = entries.get(address);
		if (e == null) {
			if (!makeRoom(now)) {
				return;
			}
			e = new Entry();
			entries.put(address, e);
		}
		e.lastSeen = now;
		forgetOldFailures(e, now);
		e.failures.addLast(now);
		if (e.failures.size() >= MAX_FAILURES) {
			e.failures.clear();
			e.lockedUntil = now.plus(LOCK);
			lastBlock = now;
			log.warn("Blocked {} from admin sign-in for {} minutes after {} wrong passwords.", address, LOCK.toMinutes(), MAX_FAILURES);
		}
	}

	/** A right password from the address: its count starts again. */
	public synchronized void succeeded(String address) {
		entries.remove(address);
	}

	/** When an address was last blocked (for {@link AttackCheck}); empty if none since the app started. */
	public synchronized Optional<Instant> lastBlock() {
		return Optional.ofNullable(lastBlock);
	}

	synchronized int trackedAddresses() {
		return entries.size();
	}

	@EventListener
	public void onFailure(AuthenticationFailureBadCredentialsEvent event) {
		address(event.getAuthentication()).ifPresent(this::failed);
	}

	@EventListener
	public void onSuccess(AuthenticationSuccessEvent event) {
		address(event.getAuthentication()).ifPresent(this::succeeded);
	}

	/** The sender's address, which Spring Security records for HTTP Basic sign-ins. */
	private static Optional<String> address(Authentication authentication) {
		return authentication.getDetails() instanceof WebAuthenticationDetails details
				? Optional.ofNullable(details.getRemoteAddress())
				: Optional.empty();
	}

	private static void forgetOldFailures(Entry e, Instant now) {
		Instant cutoff = now.minus(WINDOW);
		while (!e.failures.isEmpty() && !e.failures.peekFirst().isAfter(cutoff)) {
			e.failures.removeFirst();
		}
	}

	/**
	 * At the limit: forget addresses that are neither blocked nor recently wrong, then the stalest unblocked one.
	 * False when every tracked address is blocked (a flood from 10,000 of them): the new one isn't tracked.
	 */
	private boolean makeRoom(Instant now) {
		if (entries.size() < MAX_ADDRESSES) {
			return true;
		}
		entries.values().removeIf(e -> {
			forgetOldFailures(e, now);
			boolean blocked = e.lockedUntil != null && now.isBefore(e.lockedUntil);
			return !blocked && e.failures.isEmpty();
		});
		if (entries.size() < MAX_ADDRESSES) {
			return true;
		}
		String stalest = null;
		Instant stalestSeen = null;
		for (Map.Entry<String, Entry> x : entries.entrySet()) {
			boolean blocked = x.getValue().lockedUntil != null && now.isBefore(x.getValue().lockedUntil);
			if (!blocked && (stalestSeen == null || x.getValue().lastSeen.isBefore(stalestSeen))) {
				stalest = x.getKey();
				stalestSeen = x.getValue().lastSeen;
			}
		}
		if (stalest == null) {
			return false;
		}
		entries.remove(stalest);
		return true;
	}
}
