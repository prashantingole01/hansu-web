package com.hansucontrols.service.config;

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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Wrong admin passwords, counted per internet address: {@link #MAX_FAILURES} within {@link #WINDOW} block the address
 * from admin sign-in for {@link #LOCK}; a right password clears its count. Spring Security reports every sign-in
 * (the listeners below); {@link SignInLockoutFilter} refuses blocked addresses before their password is checked.
 * Counts live in memory, so a restart clears them.
 * <p>
 * They are also counted from all addresses together (decided 2026-12-28), against a botnet whose thousands of
 * addresses each stay under the block: {@link #MAX_FAILURES_OVERALL} within {@link #OVERALL_WINDOW} pause admin
 * sign-in for {@link #PAUSE}. Addresses that signed in with the right password within {@link #KNOWN_FOR} skip the
 * pause (their own block still applies), so a long attack can't keep the client out of admin. IPv6 addresses are
 * known by their /64 network, which outlives the device's changing addresses within it.
 */
public class SignInLockout {

	static final int MAX_FAILURES = 5;
	static final Duration WINDOW = Duration.ofMinutes(15);
	static final Duration LOCK = Duration.ofMinutes(15);
	/** Addresses tracked at once; beyond this the stalest are forgotten, so a flood can't fill the memory. */
	static final int MAX_ADDRESSES = 10_000;
	static final int MAX_FAILURES_OVERALL = 20;
	static final Duration OVERALL_WINDOW = Duration.ofHours(1);
	static final Duration PAUSE = Duration.ofHours(1);
	static final Duration KNOWN_FOR = Duration.ofDays(30);
	/** Known addresses remembered at once; beyond this the least recently seen is forgotten. */
	static final int MAX_KNOWN = 100;

	private static final Logger log = LoggerFactory.getLogger(SignInLockout.class);

	private final Clock clock;
	private final Map<String, Entry> entries = new HashMap<>(); // guarded by this
	private Instant lastBlock; // guarded by this; null until an address is blocked or sign-in is paused
	private final Deque<Instant> overallFailures = new ArrayDeque<>(); // guarded by this; within OVERALL_WINDOW
	private Instant pausedUntil; // guarded by this; null when sign-in isn't paused
	// Last right password per address (IPv6 by /64), least recently seen first. Guarded by this.
	private final Map<String, Instant> known = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Instant> eldest) {
			return size() > MAX_KNOWN;
		}
	};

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

	/**
	 * How much longer admin sign-in is paused for the address because of wrong passwords from everywhere; empty when
	 * it isn't paused, or the address signed in with the right password within {@link #KNOWN_FOR}.
	 */
	public synchronized Optional<Duration> remainingPause(String address) {
		Instant now = clock.instant();
		if (pausedUntil == null || !now.isBefore(pausedUntil)) {
			return Optional.empty();
		}
		Instant seen = known.get(RateLimiter.key(address));
		if (seen != null && now.isBefore(seen.plus(KNOWN_FOR))) {
			return Optional.empty();
		}
		return Optional.of(Duration.between(now, pausedUntil));
	}

	/** When the pause ends, while admin sign-in is paused (for {@link AttackCheck}). */
	public synchronized Optional<Instant> pausedUntil() {
		return pausedUntil != null && clock.instant().isBefore(pausedUntil) ? Optional.of(pausedUntil) : Optional.empty();
	}

	/** A wrong password from the address; the last one allowed blocks it. */
	public synchronized void failed(String address) {
		Instant now = clock.instant();
		countOverall(now); // first, so a flood of new addresses counts even when they can't all be tracked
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

	/** A right password from the address: its count starts again, and it skips a pause for {@link #KNOWN_FOR}. */
	public synchronized void succeeded(String address) {
		entries.remove(address);
		known.put(RateLimiter.key(address), clock.instant());
	}

	private void countOverall(Instant now) {
		Instant cutoff = now.minus(OVERALL_WINDOW);
		while (!overallFailures.isEmpty() && !overallFailures.peekFirst().isAfter(cutoff)) {
			overallFailures.removeFirst();
		}
		overallFailures.addLast(now);
		while (overallFailures.size() > MAX_FAILURES_OVERALL) {
			overallFailures.removeFirst(); // during a pause; only known addresses get as far as a password check then
		}
		boolean paused = pausedUntil != null && now.isBefore(pausedUntil);
		if (overallFailures.size() >= MAX_FAILURES_OVERALL && !paused) {
			overallFailures.clear();
			pausedUntil = now.plus(PAUSE);
			lastBlock = now;
			log.warn("Paused admin sign-in for {} minutes after {} wrong passwords from all addresses within {} minutes; "
							+ "addresses that signed in with the right password in the last {} days can still sign in.",
					PAUSE.toMinutes(), MAX_FAILURES_OVERALL, OVERALL_WINDOW.toMinutes(), KNOWN_FOR.toDays());
		}
	}

	synchronized int knownAddresses() {
		return known.size();
	}

	/** When an address was last blocked or sign-in paused (for {@link AttackCheck}); empty if neither since the start. */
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
