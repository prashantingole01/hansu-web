package com.hansucontrols.service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * Applies {@link RateLimiter} to public traffic: every request except the admin API, whose calls need the password
 * (and wrong passwords are limited by SignInLockout). Stored files and catalogue PDFs also count their bytes.
 * Over a limit, the answer is 429 with Retry-After: JSON for API calls (like the API's other errors), a plain page
 * for anything else.
 */
class RateLimitFilter extends OncePerRequestFilter {

	static final String MESSAGE = "Too many requests from your network. Please try again after some time.";

	private static final String CATALOGUE_FILES = "/api/catalogues/";

	private final RateLimiter limiter;

	RateLimitFilter(RateLimiter limiter) {
		this.limiter = limiter;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return request.getRequestURI().startsWith("/api/admin/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String address = request.getRemoteAddr();
		Optional<Duration> wait = limiter.request(address);
		if (wait.isEmpty() && isDownload(request.getRequestURI())) {
			wait = limiter.downloadWait(address);
			if (wait.isEmpty()) {
				CountingResponse counting = new CountingResponse(response);
				try {
					chain.doFilter(request, counting);
				} finally {
					limiter.downloaded(address, counting.bytes);
				}
				return;
			}
		}
		if (wait.isPresent()) {
			refuse(request, response, wait.get());
			return;
		}
		chain.doFilter(request, response);
	}

	/** A stored file (/api/files/...) or a catalogue PDF (/api/catalogues/{id}/{name}), not the catalogue list. */
	static boolean isDownload(String path) {
		return path.startsWith("/api/files/")
				|| path.startsWith(CATALOGUE_FILES) && path.indexOf('/', CATALOGUE_FILES.length()) > 0;
	}

	private static void refuse(HttpServletRequest request, HttpServletResponse response, Duration wait) throws IOException {
		long seconds = Math.max(1, (wait.toMillis() + 999) / 1000);
		response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
		response.setCharacterEncoding("UTF-8");
		if (request.getRequestURI().startsWith("/api/") || request.getRequestURI().startsWith("/actuator")) {
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\""
					+ MESSAGE + "\"}");
		} else {
			// No styles: the page's Content-Security-Policy allows no inline ones, and plain text reads fine.
			response.setContentType(MediaType.TEXT_HTML_VALUE);
			response.getWriter().write("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
					+ "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
					+ "<title>Too many requests</title></head><body><p>" + MESSAGE + "</p></body></html>");
		}
	}

	/** Counts the bytes of the body as they are written, so a cancelled download counts only what was sent. */
	static final class CountingResponse extends HttpServletResponseWrapper {
		long bytes;
		private ServletOutputStream stream;

		CountingResponse(HttpServletResponse response) {
			super(response);
		}

		@Override
		public ServletOutputStream getOutputStream() throws IOException {
			if (stream == null) {
				ServletOutputStream out = super.getOutputStream();
				stream = new ServletOutputStream() {
					@Override
					public void write(int b) throws IOException {
						out.write(b);
						bytes++;
					}

					@Override
					public void write(byte[] b, int off, int len) throws IOException {
						out.write(b, off, len);
						bytes += len;
					}

					@Override
					public void flush() throws IOException {
						out.flush();
					}

					@Override
					public void close() throws IOException {
						out.close();
					}

					@Override
					public boolean isReady() {
						return out.isReady();
					}

					@Override
					public void setWriteListener(WriteListener listener) {
						out.setWriteListener(listener);
					}
				};
			}
			return stream;
		}
	}
}
