package com.example.store.config;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** The counting rules, on a clock the test moves by hand. */
class SignInLockoutTest {

	static final String BOT = "203.0.113.7";

	/** A clock that only moves when told to. */
	static class TestClock extends Clock {
		Instant now = Instant.parse("2026-12-26T10:00:00Z");

		void advance(Duration d) {
			now = now.plus(d);
		}

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}
	}

	TestClock clock = new TestClock();
	SignInLockout lockout = new SignInLockout(clock);

	void fail(String address, int times) {
		for (int i = 0; i < times; i++) {
			lockout.failed(address);
		}
	}

	@Test
	void theFifthWrongPasswordBlocksForFifteenMinutes() {
		fail(BOT, 4);
		assertThat(lockout.remainingLock(BOT)).isEmpty();

		lockout.failed(BOT);
		assertThat(lockout.remainingLock(BOT)).hasValue(Duration.ofMinutes(15));

		clock.advance(Duration.ofMinutes(15).minusSeconds(1));
		assertThat(lockout.remainingLock(BOT)).hasValue(Duration.ofSeconds(1));
		clock.advance(Duration.ofSeconds(1));
		assertThat(lockout.remainingLock(BOT)).isEmpty();
	}

	@Test
	void theLastBlockIsRemembered() {
		assertThat(lockout.lastBlock()).isEmpty();
		fail(BOT, 4);
		assertThat(lockout.lastBlock()).as("4 wrong passwords block nothing").isEmpty();

		Instant blockedAt = clock.instant();
		lockout.failed(BOT);
		assertThat(lockout.lastBlock()).contains(blockedAt);

		clock.advance(Duration.ofMinutes(3));
		fail("198.51.100.9", 5);
		assertThat(lockout.lastBlock()).contains(blockedAt.plus(Duration.ofMinutes(3)));
	}

	@Test
	void afterTheBlockTheCountStartsAgain() {
		fail(BOT, 5);
		clock.advance(Duration.ofMinutes(15));

		fail(BOT, 4);
		assertThat(lockout.remainingLock(BOT)).isEmpty();
		lockout.failed(BOT);
		assertThat(lockout.remainingLock(BOT)).isPresent();
	}

	@Test
	void wrongPasswordsOlderThanFifteenMinutesAreForgotten() {
		fail(BOT, 4);
		clock.advance(Duration.ofMinutes(15));

		fail(BOT, 4);
		assertThat(lockout.remainingLock(BOT)).as("only 4 in the last 15 minutes").isEmpty();
		lockout.failed(BOT);
		assertThat(lockout.remainingLock(BOT)).isPresent();
	}

	@Test
	void aRightPasswordClearsTheCount() {
		fail(BOT, 4);
		lockout.succeeded(BOT);

		fail(BOT, 4);
		assertThat(lockout.remainingLock(BOT)).isEmpty();
	}

	@Test
	void addressesAreCountedSeparately() {
		fail(BOT, 5);

		assertThat(lockout.remainingLock(BOT)).isPresent();
		assertThat(lockout.remainingLock("198.51.100.4")).isEmpty();
	}

	@Test
	void aFloodOfAddressesCantFillTheMemoryOrFreeABlockedOne() {
		fail(BOT, 5);
		for (int i = 0; i < SignInLockout.MAX_ADDRESSES + 500; i++) {
			clock.advance(Duration.ofMillis(1));
			lockout.failed("10.0." + (i / 250) + "." + (i % 250));
		}

		assertThat(lockout.trackedAddresses()).isLessThanOrEqualTo(SignInLockout.MAX_ADDRESSES);
		assertThat(lockout.remainingLock(BOT)).as("the blocked address is kept").isPresent();
	}
}
