package com.example.store.config;

import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The uptime monitor's attack check (decided 2026-12-28), at {@code GET /actuator/attacks}: 200
 * {@code {"status":"CLEAR"}}, or 503 {@code {"status":"ATTACK", ...}} for {@link #RED_FOR} after the last
 * wrong-password block ({@link SignInLockout}) or rate-limit refusal ({@link RateLimiter}). The uptime monitor that
 * watches the site watches this address too, so its usual "down" alert tells someone that blocks or floods are
 * happening; the server log names the addresses. Fifteen minutes is long enough for a monitor checking every 5 minutes
 * to see it. It is not part of /actuator/health, so an attack never makes the site itself look down.
 * <p>
 * The answer is public, so it gives times only, never addresses. Times are India time, for the client's team.
 */
@Endpoint(id = "attacks")
public class AttackCheck {

	static final Duration RED_FOR = Duration.ofMinutes(15);
	private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	private final SignInLockout lockout;
	private final RateLimiter limiter;
	private final Clock clock;

	public AttackCheck(SignInLockout lockout, RateLimiter limiter, Clock clock) {
		this.lockout = lockout;
		this.limiter = limiter;
		this.clock = clock;
	}

	@ReadOperation
	public WebEndpointResponse<Map<String, String>> check() {
		Instant since = clock.instant().minus(RED_FOR);
		Optional<Instant> block = lockout.lastBlock().filter(since::isBefore);
		Optional<Instant> refusal = limiter.lastRefusal().filter(since::isBefore);
		if (block.isEmpty() && refusal.isEmpty()) {
			return new WebEndpointResponse<>(Map.of("status", "CLEAR"), WebEndpointResponse.STATUS_OK);
		}
		Map<String, String> body = new LinkedHashMap<>();
		body.put("status", "ATTACK");
		block.ifPresent(t -> body.put("lastSignInBlock", indiaTime(t)));
		refusal.ifPresent(t -> body.put("lastRateLimit", indiaTime(t)));
		Instant latest = Stream.of(block, refusal).flatMap(Optional::stream).max(Instant::compareTo).orElseThrow();
		body.put("clearsAt", indiaTime(latest.plus(RED_FOR)));
		return new WebEndpointResponse<>(body, WebEndpointResponse.STATUS_SERVICE_UNAVAILABLE);
	}

	private static String indiaTime(Instant t) {
		return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(t.truncatedTo(ChronoUnit.SECONDS).atZone(INDIA)); // 2026-12-28T12:04:00+05:30
	}
}
