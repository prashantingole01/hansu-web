package com.hansucontrols.service.config;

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

	int botnetAddresses = 0;

	/** One wrong password from each of a botnet's new addresses: none of them gets near its own block. */
	void botnet(int guesses) {
		for (int i = 0; i < guesses; i++, botnetAddresses++) {
			lockout.failed("10.9." + botnetAddresses / 250 + "." + botnetAddresses % 250);
		}
	}

	@Test
	void twentyWrongPasswordsFromAllAddressesPauseSignInForAnHour() {
		botnet(19);
		assertThat(lockout.remainingPause("198.51.100.1")).isEmpty();

		Instant pausedAt = clock.instant();
		botnet(1);
		assertThat(lockout.remainingPause("198.51.100.1")).hasValue(Duration.ofHours(1));
		assertThat(lockout.remainingLock("10.9.0.19")).as("no single address is blocked").isEmpty();
		assertThat(lockout.pausedUntil()).contains(pausedAt.plus(Duration.ofHours(1)));
		assertThat(lockout.lastBlock()).as("for the attack check").contains(pausedAt);

		clock.advance(Duration.ofHours(1));
		assertThat(lockout.remainingPause("198.51.100.1")).isEmpty();
		assertThat(lockout.pausedUntil()).isEmpty();
	}

	@Test
	void theOverallCountForgetsWrongPasswordsOlderThanAnHour() {
		botnet(19);
		clock.advance(Duration.ofHours(1));
		botnet(19);
		assertThat(lockout.remainingPause("198.51.100.1")).isEmpty();
		botnet(1);
		assertThat(lockout.remainingPause("198.51.100.1")).isPresent();
	}

	@Test
	void anAddressThatSignedInWithinThirtyDaysSkipsThePauseButNotItsOwnBlock() {
		lockout.succeeded("198.51.100.10");
		clock.advance(Duration.ofDays(30).minusMinutes(1));
		botnet(20);
		assertThat(lockout.remainingPause("198.51.100.10")).isEmpty();
		assertThat(lockout.remainingPause("198.51.100.11")).isPresent();

		fail("198.51.100.10", 5);
		assertThat(lockout.remainingLock("198.51.100.10")).isPresent();
	}

	@Test
	void aSignInThirtyDaysAgoNoLongerCounts() {
		lockout.succeeded("198.51.100.10");
		clock.advance(Duration.ofDays(30));
		botnet(20);
		assertThat(lockout.remainingPause("198.51.100.10")).isPresent();
	}

	@Test
	void anIpv6NetworkIsKnownAsAWhole() {
		lockout.succeeded("2001:db8:1:2::10");
		botnet(20);
		assertThat(lockout.remainingPause("2001:db8:1:2:abcd::99")).as("the device's next address").isEmpty();
		assertThat(lockout.remainingPause("2001:db8:1:3::10")).as("another network").isPresent();
	}

	@Test
	void knownAddressesStayBounded() {
		for (int i = 0; i <= SignInLockout.MAX_KNOWN; i++) {
			lockout.succeeded("10.1." + i / 250 + "." + i % 250);
		}
		assertThat(lockout.knownAddresses()).isEqualTo(SignInLockout.MAX_KNOWN);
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
