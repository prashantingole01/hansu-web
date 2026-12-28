package com.hansucontrols.service.config;

import com.hansucontrols.service.config.SignInLockoutTest.TestClock;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

	static final int MB = 1024 * 1024;

	RateLimiter limiter = new RateLimiter(new TestClock());
	RateLimitFilter filter = new RateLimitFilter(limiter);
	int served;
	static final byte[] CHUNK = new byte[MB];

	/**
	 * Sends a GET from the address; the "controller" writes {@code bodyBytes} bytes, which the response throws away
	 * (keeping 20 MB bodies would make the test slow). The 429 answers are written as text, and kept.
	 */
	MockHttpServletResponse get(String path, String address, int bodyBytes) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		request.setRemoteAddr(address);
		MockHttpServletResponse response = new MockHttpServletResponse() {
			@Override
			public ServletOutputStream getOutputStream() {
				return new ServletOutputStream() {
					@Override
					public void write(int b) {
					}

					@Override
					public void write(byte[] b, int off, int len) {
					}

					@Override
					public boolean isReady() {
						return true;
					}

					@Override
					public void setWriteListener(WriteListener listener) {
					}
				};
			}
		};
		FilterChain chain = (req, res) -> {
			served++;
			for (int left = bodyBytes; left > 0; left -= CHUNK.length) {
				res.getOutputStream().write(CHUNK, 0, Math.min(left, CHUNK.length));
			}
		};
		filter.doFilter(request, response, chain);
		return response;
	}

	@Test
	void theRequestAfterTheLimitGets429WithTheMessage() throws Exception {
		for (int i = 0; i < 600; i++) {
			assertThat(get("/api/site", "203.0.113.1", 10).getStatus()).isEqualTo(200);
		}

		MockHttpServletResponse api = get("/api/site", "203.0.113.1", 10);
		assertThat(api.getStatus()).isEqualTo(429);
		assertThat(api.getHeader("Retry-After")).isEqualTo("1");
		assertThat(api.getContentType()).startsWith("application/problem+json");
		assertThat(api.getContentAsString()).contains("\"status\":429",
				"\"detail\":\"Too many requests from your network. Please try again after some time.\"");

		MockHttpServletResponse page = get("/catalogues", "203.0.113.1", 10);
		assertThat(page.getStatus()).isEqualTo(429);
		assertThat(page.getContentType()).startsWith("text/html");
		assertThat(page.getContentAsString()).contains("<p>Too many requests from your network. Please try again after some time.</p>");
		assertThat(served).isEqualTo(600);
	}

	@Test
	void theAdminApiIsNotCounted() throws Exception {
		for (int i = 0; i < 700; i++) {
			assertThat(get("/api/admin/catalogues", "203.0.113.1", 10).getStatus()).isEqualTo(200);
		}
		assertThat(limiter.request("203.0.113.1")).isEmpty();
	}

	@Test
	void downloadsCountTheBytesSent() throws Exception {
		// 25 catalogues of 20 MB fill the 500 MB; the 26th waits, while pages and the catalogue list still load.
		for (int i = 0; i < 25; i++) {
			assertThat(get("/api/catalogues/3/Flameproof.pdf", "203.0.113.1", 20 * MB).getStatus()).isEqualTo(200);
		}
		MockHttpServletResponse refused = get("/api/files/catalogues/x.pdf", "203.0.113.1", 20 * MB);
		assertThat(refused.getStatus()).isEqualTo(429);
		assertThat(Long.parseLong(refused.getHeader("Retry-After"))).isPositive();
		assertThat(get("/api/catalogues", "203.0.113.1", 2000).getStatus()).isEqualTo(200);
		assertThat(get("/catalogues", "203.0.113.1", 2000).getStatus()).isEqualTo(200);
		assertThat(get("/api/files/photos/y.jpg", "203.0.113.2", 50_000).getStatus()).as("another address").isEqualTo(200);
	}

	@Test
	void whatCountsAsADownload() {
		assertThat(RateLimitFilter.isDownload("/api/files/catalogues/x.pdf")).isTrue();
		assertThat(RateLimitFilter.isDownload("/api/catalogues/3/Flameproof.pdf")).isTrue();
		assertThat(RateLimitFilter.isDownload("/api/catalogues")).isFalse();
		assertThat(RateLimitFilter.isDownload("/api/catalogues/")).isFalse();
		assertThat(RateLimitFilter.isDownload("/api/site")).isFalse();
		assertThat(RateLimitFilter.isDownload("/logo.png")).isFalse();
	}
}
