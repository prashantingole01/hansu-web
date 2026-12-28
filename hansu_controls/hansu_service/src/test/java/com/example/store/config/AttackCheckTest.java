package com.example.store.config;

import com.example.store.config.SignInLockoutTest.TestClock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** When the uptime monitor's attack check is red, on a clock the test moves by hand (starts 2026-12-26 10:00 UTC). */
class AttackCheckTest {

	TestClock clock = new TestClock();
	SignInLockout lockout = new SignInLockout(clock);
	RateLimiter limiter = new RateLimiter(clock);
	AttackCheck check = new AttackCheck(lockout, limiter, clock);

	void block(String address) {
		for (int i = 0; i < SignInLockout.MAX_FAILURES; i++) {
			lockout.failed(address);
		}
	}

	void flood(String address) {
		for (int i = 0; i <= RateLimiter.REQUESTS_PER_MINUTE; i++) {
			limiter.request(address);
		}
	}

	@Test
	void clearWhenNothingHasHappened() {
		WebEndpointResponse<Map<String, String>> answer = check.check();
		assertThat(answer.getStatus()).isEqualTo(200);
		assertThat(answer.getBody()).isEqualTo(Map.of("status", "CLEAR"));
	}

	@Test
	void wrongPasswordsThatDontBlockAreNotAnAttack() {
		lockout.failed("203.0.113.7");
		lockout.failed("203.0.113.7");
		assertThat(check.check().getStatus()).isEqualTo(200);
	}

	@Test
	void aSignInBlockIsRedForFifteenMinutesInIndiaTime() {
		block("203.0.113.7");

		WebEndpointResponse<Map<String, String>> answer = check.check();
		assertThat(answer.getStatus()).isEqualTo(503);
		assertThat(answer.getBody()).containsExactly(
				Map.entry("status", "ATTACK"),
				Map.entry("lastSignInBlock", "2026-12-26T15:30:00+05:30"),
				Map.entry("clearsAt", "2026-12-26T15:45:00+05:30"));
		assertThat(answer.getBody().toString()).as("no addresses in a public answer").doesNotContain("203.0.113.7");

		clock.advance(Duration.ofMinutes(15).minusSeconds(1));
		assertThat(check.check().getStatus()).isEqualTo(503);
		clock.advance(Duration.ofSeconds(1));
		assertThat(check.check().getStatus()).isEqualTo(200);
	}

	@Test
	void aFloodIsRedForFifteenMinutesAfterTheLastRefusal() {
		flood("198.51.100.4");
		assertThat(check.check().getBody()).containsEntry("lastRateLimit", "2026-12-26T15:30:00+05:30");

		clock.advance(Duration.ofMinutes(10));
		flood("198.51.100.4"); // still flooding 10 minutes later
		clock.advance(Duration.ofMinutes(10));
		WebEndpointResponse<Map<String, String>> answer = check.check();
		assertThat(answer.getStatus()).as("15 minutes after the last refusal, not the first").isEqualTo(503);
		assertThat(answer.getBody()).containsEntry("clearsAt", "2026-12-26T15:55:00+05:30");

		clock.advance(Duration.ofMinutes(5));
		assertThat(check.check().getStatus()).isEqualTo(200);
	}

	@Test
	void aSignInPauseIsRedForTheWholeHour() {
		for (int i = 0; i < SignInLockout.MAX_FAILURES_OVERALL; i++) {
			lockout.failed("10.9.0." + i);
		}
		WebEndpointResponse<Map<String, String>> answer = check.check();
		assertThat(answer.getStatus()).isEqualTo(503);
		assertThat(answer.getBody()).containsExactly(
				Map.entry("status", "ATTACK"),
				Map.entry("lastSignInBlock", "2026-12-26T15:30:00+05:30"),
				Map.entry("signInPausedUntil", "2026-12-26T16:30:00+05:30"),
				Map.entry("clearsAt", "2026-12-26T16:30:00+05:30"));

		clock.advance(Duration.ofMinutes(59));
		assertThat(check.check().getStatus()).as("still paused, though the block is older than 15 minutes").isEqualTo(503);
		clock.advance(Duration.ofMinutes(1));
		assertThat(check.check().getStatus()).isEqualTo(200);
	}

	@Test
	void bothAtOnceShowBothTimes() {
		block("203.0.113.7");
		clock.advance(Duration.ofMinutes(2));
		flood("198.51.100.4");

		assertThat(check.check().getBody()).containsExactly(
				Map.entry("status", "ATTACK"),
				Map.entry("lastSignInBlock", "2026-12-26T15:30:00+05:30"),
				Map.entry("lastRateLimit", "2026-12-26T15:32:00+05:30"),
				Map.entry("clearsAt", "2026-12-26T15:47:00+05:30"));
	}
}
