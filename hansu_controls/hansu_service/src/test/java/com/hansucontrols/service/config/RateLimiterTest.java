package com.hansucontrols.service.config;

import com.hansucontrols.service.config.SignInLockoutTest.TestClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

	static final long MB = 1024 * 1024;

	TestClock clock = new TestClock();
	RateLimiter limiter = new RateLimiter(clock);

	int allowed(String address, int tries) {
		int ok = 0;
		for (int i = 0; i < tries; i++) {
			if (limiter.request(address).isEmpty()) {
				ok++;
			}
		}
		return ok;
	}

	@Test
	void sixHundredRequestsAMinuteThenAWait() {
		assertThat(allowed("203.0.113.1", 600)).isEqualTo(600);

		assertThat(limiter.request("203.0.113.1")).contains(Duration.ofMillis(100)); // one request refills every 100 ms
	}

	@Test
	void theLastRefusalIsRemembered() {
		allowed("203.0.113.1", 600);
		assertThat(limiter.lastRefusal()).as("600 requests are all allowed").isEmpty();

		limiter.request("203.0.113.1");
		assertThat(limiter.lastRefusal()).contains(clock.instant());

		clock.advance(Duration.ofMinutes(20));
		limiter.downloaded("203.0.113.2", 501 * MB);
		limiter.downloadWait("203.0.113.2");
		assertThat(limiter.lastRefusal()).as("a refused download counts too").contains(clock.instant());
	}

	@Test
	void theAllowanceRefillsSteadily() {
		allowed("203.0.113.1", 600);

		clock.advance(Duration.ofSeconds(6));
		assertThat(allowed("203.0.113.1", 100)).as("60 refilled in 6 s").isEqualTo(60);

		clock.advance(Duration.ofMinutes(5));
		assertThat(allowed("203.0.113.1", 700)).as("never more than 600 saved up").isEqualTo(600);
	}

	@Test
	void eachAddressHasItsOwnAllowance() {
		allowed("203.0.113.1", 600);

		assertThat(limiter.request("203.0.113.1")).isPresent();
		assertThat(limiter.request("203.0.113.2")).isEmpty();
	}

	@Test
	void anIpv6NetworkCountsAsOneAddress() {
		allowed("2001:db8:1:2::1", 300);
		allowed("2001:db8:1:2:ffff:ffff:ffff:9", 300);

		assertThat(limiter.request("2001:db8:1:2:abcd::7")).as("same /64").isPresent();
		assertThat(limiter.request("2001:db8:1:3::1")).as("another /64").isEmpty();
		assertThat(RateLimiter.key("2001:0db8:0001:0002:0000:0000:0000:0001")).isEqualTo("2001:db8:1:2::/64");
		assertThat(RateLimiter.key("::ffff:203.0.113.9")).isEqualTo("203.0.113.9");
		assertThat(RateLimiter.key("203.0.113.9")).isEqualTo("203.0.113.9");
	}

	@Test
	void fiveHundredMegabytesOfDownloadsAnHour() {
		String a = "203.0.113.1";
		assertThat(limiter.downloadWait(a)).isEmpty();
		limiter.downloaded(a, 499 * MB);
		assertThat(limiter.downloadWait(a)).as("1 MB left").isEmpty();

		limiter.downloaded(a, 20 * MB); // a download in progress may go past the limit...
		Duration wait = limiter.downloadWait(a).orElseThrow();
		// ...and the next waits until the 19 MB over have refilled: 500 MB an hour is 1 MB every 7.2 s.
		assertThat(wait).isBetween(Duration.ofMillis(19 * 7200), Duration.ofMillis(19 * 7200 + 10));

		clock.advance(wait);
		assertThat(limiter.downloadWait(a)).isEmpty();
		assertThat(limiter.request(a)).as("pages still load meanwhile").isEmpty();
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void aFloodIsLoggedOnceEveryTenMinutes(CapturedOutput output) {
		String bot = "203.0.113.66";
		for (int second = 0; second < 15 * 60; second++) { // 15 minutes of 50 requests a second
			allowed(bot, 50);
			clock.advance(Duration.ofSeconds(1));
		}

		assertThat(output.getOut().split("Rate limit: 203.0.113.66 sent more than 600", -1)).hasSize(3); // 2 warnings
	}

	@Test
	void memoryStaysBoundedByForgettingTheLeastRecentlySeen() {
		allowed("198.51.100.1", 600);
		for (int i = 0; i < RateLimiter.MAX_ADDRESSES + 50; i++) {
			limiter.request("10." + (i >> 16 & 0xFF) + "." + (i >> 8 & 0xFF) + "." + (i & 0xFF));
		}

		assertThat(limiter.trackedAddresses()).isEqualTo(RateLimiter.MAX_ADDRESSES);
		assertThat(limiter.request("198.51.100.1")).as("forgotten, so it starts afresh").isEmpty();
	}
}
