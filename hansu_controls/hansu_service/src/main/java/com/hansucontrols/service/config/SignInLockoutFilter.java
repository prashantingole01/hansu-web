package com.hansucontrols.service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * Answers 429 to a request that carries a username and password (HTTP Basic) from an address {@link SignInLockout}
 * has blocked, or while it has paused sign-in for that address, before the password is checked: a blocked bot costs
 * no password hashing. Requests without a password, such as the website's pages, are never blocked.
 */
class SignInLockoutFilter extends OncePerRequestFilter {

	private final SignInLockout lockout;

	SignInLockoutFilter(SignInLockout lockout) {
		this.lockout = lockout;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String auth = request.getHeader(HttpHeaders.AUTHORIZATION);
		return auth == null || !auth.regionMatches(true, 0, "Basic ", 0, 6);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String address = request.getRemoteAddr();
		Optional<Duration> blocked = lockout.remainingLock(address);
		Optional<Duration> left = blocked.or(() -> lockout.remainingPause(address));
		if (left.isEmpty()) {
			chain.doFilter(request, response);
			return;
		}
		long seconds = Math.max(1, left.get().toSeconds() + (left.get().toNanosPart() > 0 ? 1 : 0));
		long minutes = (seconds + 59) / 60;
		String wait = "Try again in " + minutes + (minutes == 1 ? " minute." : " minutes.");
		String detail = (blocked.isPresent() ? "Too many wrong passwords. " : "Sign-in is paused for security. ") + wait;
		response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		// The same shape as the API's other errors (ProblemDetail); the admin page shows "detail".
		response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\"" + detail + "\"}");
	}
}
