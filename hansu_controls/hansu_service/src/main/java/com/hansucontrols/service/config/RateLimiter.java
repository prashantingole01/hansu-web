package com.hansucontrols.service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Limits public traffic per visitor address (decided 2026-12-28): at most {@value #REQUESTS_PER_MINUTE} requests a
 * minute, and {@value #DOWNLOAD_MB_PER_HOUR} MB of stored files (catalogue PDFs, photos) an hour. A full browse of
 * 10 full tabs is about 310 requests, so real visitors, even several sharing an office's address, never notice; a bot
 * flooding the site is stopped within seconds. Downloads are counted in bytes because PDF viewers fetch one PDF in
 * many small pieces.
 * <p>
 * Each limit is a bucket that refills steadily: 600 requests refill at 10 a second, 500 MB at 500 MB an hour, so
 * a visitor may use a whole bucket at once and then waits only until enough has refilled. Counts are kept in memory
 * (a restart clears them) for at most {@value #MAX_ADDRESSES} addresses; past that the least recently seen is
 * forgotten. IPv6 addresses are counted by their /64 network, since one connection usually holds a whole /64.
 * Refusals are logged as a warning at most once every {@value #WARN_EVERY_MINUTES} minutes per address and limit,
 * so a flood doesn't flood the log too.
 */
public class RateLimiter {

	public static final int REQUESTS_PER_MINUTE = 600;
	public static final int DOWNLOAD_MB_PER_HOUR = 500;
	static final int MAX_ADDRESSES = 20_000;
	static final int WARN_EVERY_MINUTES = 10;

	private static final double REQUESTS_PER_MILLI = REQUESTS_PER_MINUTE / 60_000.0;
	private static final double DOWNLOAD_BYTES = DOWNLOAD_MB_PER_HOUR * 1024.0 * 1024.0;
	private static final double DOWNLOAD_BYTES_PER_MILLI = DOWNLOAD_BYTES / 3_600_000.0;
	private static final long WARN_EVERY_MILLIS = WARN_EVERY_MINUTES * 60_000L;
	private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

	private final Clock clock;
	private long lastRefusal = -1; // guarded by this; epoch millis, -1 until a request or download is refused
	// Access order: the eldest entry is the address seen least recently.
	private final Map<String, Visitor> visitors = new LinkedHashMap<>(256, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Visitor> eldest) {
			return size() > MAX_ADDRESSES;
		}
	};

	public RateLimiter(Clock clock) {
		this.clock = clock;
	}

	/** Counts one request; empty if it may go ahead, otherwise how long until the address may send another. */
	public synchronized Optional<Duration> request(String address) {
		Visitor v = visitor(address);
		v.requests.refill(REQUESTS_PER_MINUTE, REQUESTS_PER_MILLI, clock.millis());
		if (v.requests.tokens >= 1) {
			v.requests.tokens -= 1;
			return Optional.empty();
		}
		Duration wait = Duration.ofMillis((long) Math.ceil((1 - v.requests.tokens) / REQUESTS_PER_MILLI));
		lastRefusal = clock.millis();
		if (v.requests.timeToWarn(clock.millis())) {
			log.warn("Rate limit: {} sent more than {} requests in a minute; refusing its requests for now.",
					key(address), REQUESTS_PER_MINUTE);
		}
		return Optional.of(wait);
	}

	/** Empty if the address may download a file now, otherwise how long until it may. */
	public synchronized Optional<Duration> downloadWait(String address) {
		Visitor v = visitor(address);
		v.downloads.refill(DOWNLOAD_BYTES, DOWNLOAD_BYTES_PER_MILLI, clock.millis());
		if (v.downloads.tokens > 0) {
			return Optional.empty();
		}
		Duration wait = Duration.ofMillis((long) Math.ceil(-v.downloads.tokens / DOWNLOAD_BYTES_PER_MILLI) + 1);
		lastRefusal = clock.millis();
		if (v.downloads.timeToWarn(clock.millis())) {
			log.warn("Rate limit: {} downloaded more than {} MB in an hour; refusing its downloads for now.",
					key(address), DOWNLOAD_MB_PER_HOUR);
		}
		return Optional.of(wait);
	}

	/** Records the bytes of a file sent to the address. A download in progress may go past the limit; the next waits longer. */
	public synchronized void downloaded(String address, long bytes) {
		Visitor v = visitor(address);
		v.downloads.refill(DOWNLOAD_BYTES, DOWNLOAD_BYTES_PER_MILLI, clock.millis());
		v.downloads.tokens -= bytes;
	}

	/** When a request or download was last refused (for {@link AttackCheck}); empty if none since the app started. */
	public synchronized Optional<Instant> lastRefusal() {
		return lastRefusal < 0 ? Optional.empty() : Optional.of(Instant.ofEpochMilli(lastRefusal));
	}

	synchronized int trackedAddresses() {
		return visitors.size();
	}

	private Visitor visitor(String address) {
		return visitors.computeIfAbsent(key(address), k -> new Visitor(clock.millis()));
	}

	/** The address as counted: IPv4 as it is, IPv6 by its first 64 bits ("2001:db8:1:2::/64"). */
	static String key(String address) {
		if (address == null || address.indexOf(':') < 0) {
			return String.valueOf(address);
		}
		try {
			InetAddress parsed = InetAddress.getByName(address); // an IP literal: no DNS lookup
			if (!(parsed instanceof Inet6Address)) {
				return parsed.getHostAddress(); // an IPv4 address written as IPv6 (::ffff:1.2.3.4)
			}
			byte[] b = parsed.getAddress();
			StringBuilder s = new StringBuilder();
			for (int i = 0; i < 8; i += 2) {
				s.append(Integer.toHexString((b[i] & 0xFF) << 8 | (b[i + 1] & 0xFF))).append(':');
			}
			return s.append(":/64").toString();
		} catch (UnknownHostException e) {
			return address;
		}
	}

	private static final class Visitor {
		final Bucket requests;
		final Bucket downloads;

		Visitor(long now) {
			requests = new Bucket(REQUESTS_PER_MINUTE, now);
			downloads = new Bucket(DOWNLOAD_BYTES, now);
		}
	}

	/** Starts full; refills at a steady rate up to its capacity. */
	private static final class Bucket {
		double tokens;
		long updated;
		long warned = Long.MIN_VALUE / 2;

		/** True, and noted, if this limit's last warning for the address is old enough for another. */
		boolean timeToWarn(long now) {
			if (now - warned < WARN_EVERY_MILLIS) {
				return false;
			}
			warned = now;
			return true;
		}

		Bucket(double capacity, long now) {
			tokens = capacity;
			updated = now;
		}

		void refill(double capacity, double perMilli, long now) {
			if (now > updated) {
				tokens = Math.min(capacity, tokens + (now - updated) * perMilli);
				updated = now;
			}
		}
	}
}
