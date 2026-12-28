package com.hansucontrols.service.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.time.Clock;

@Configuration
public class SecurityConfig {

	/**
	 * Content-Security-Policy: the browser runs scripts and loads styles, fonts, images and API calls only from this
	 * site, so a script that got into a page some other way could neither load more code nor send data elsewhere.
	 * No plugins (object), no changing the page's base address, forms post only here, and only this site may frame it
	 * (as X-Frame-Options). The built website needs nothing more: one script and one stylesheet from /assets, fonts
	 * served from the site, no inline code. Links to other sites (Google Maps, tel:, mailto:) aren't affected.
	 */
	public static final String CONTENT_SECURITY_POLICY =
			"default-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'self'";

	/**
	 * Responses that get the policy: all but stored files and catalogue PDFs. A policy adds nothing to an image or
	 * a PDF, and object-src 'none' can stop Chrome's built-in viewer from showing a PDF.
	 */
	private static final RequestMatcher NOT_A_FILE = new NegatedRequestMatcher(new OrRequestMatcher(
			PathPatternRequestMatcher.withDefaults().matcher("/api/files/**"),
			PathPatternRequestMatcher.withDefaults().matcher("/api/catalogues/*/*")));

	/**
	 * Public: the website itself (pages and their files, see WebsiteConfig), reading the site content (company
	 * details, home page photos), the catalogue list and its PDFs (plus the parked product catalogue).
	 * Admin: everything under /api/admin (HTTP Basic, checked against the admin_users table by
	 * account.AdminUserDetailsService). An address with too many wrong passwords is refused with 429 for a while
	 * (SignInLockout), before its password is checked.
	 * <p>
	 * Public traffic is limited per address (RateLimiter): 600 requests a minute and 500 MB of downloads an hour.
	 * <p>
	 * CSRF: sessions are stateless, and writes to /api must carry the header
	 * "X-Requested-With: XMLHttpRequest". A cross-site page cannot add a custom header without
	 * a CORS preflight, and no CORS origins are allowed, so a forged form post (including a
	 * multipart file upload) is refused with 403. API clients such as curl just add the header.
	 */
	/** What the website reads without signing in: its content, the catalogue PDFs and the stored files. */
	private static final String[] PUBLIC_API = {"/api/site", "/api/catalogues", "/api/catalogues/**", "/api/files/**"};

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, SignInLockout lockout, RateLimiter limiter) throws Exception {
		return http
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.GET, PUBLIC_API).permitAll()
						// HEAD asks for the same answer without the body: link checkers and download managers use it.
						.requestMatchers(HttpMethod.HEAD, PUBLIC_API).permitAll()
						.requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**").permitAll()
						.requestMatchers(HttpMethod.HEAD, "/api/products", "/api/products/**").permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/actuator/health", "/actuator/attacks", "/error").permitAll()
						.requestMatchers("/api/**", "/actuator/**").hasRole("ADMIN")
						// The website: every other GET is a page or one of its files.
						.requestMatchers(HttpMethod.GET, "/**").permitAll()
						.requestMatchers(HttpMethod.HEAD, "/**").permitAll()
						.anyRequest().denyAll())
				.httpBasic(Customizer.withDefaults())
				.addFilterBefore(new SignInLockoutFilter(lockout), BasicAuthenticationFilter.class)
				// Early, so a flood costs little; after the header writer, so a 429 still gets the security headers.
				.addFilterAfter(new RateLimitFilter(limiter), HeaderWriterFilter.class)
				// Pages may be framed only by this site (no clickjacking from other sites); the drawing page shows
				// uploaded PDFs in an iframe on the same site. Other sites learn only this site's address from a
				// link, never the page's (Referrer-Policy).
				.headers(h -> h
						.frameOptions(f -> f.sameOrigin())
						.referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
						.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(NOT_A_FILE,
								new ContentSecurityPolicyHeaderWriter(CONTENT_SECURITY_POLICY))))
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(csrf -> csrf.ignoringRequestMatchers(SecurityConfig::isApiCallFromScript))
				.build();
	}

	private static boolean isApiCallFromScript(HttpServletRequest request) {
		return request.getRequestURI().startsWith("/api/")
				&& "XMLHttpRequest".equals(request.getHeader("X-Requested-With"));
	}

	/** Counts wrong admin passwords per address; its listeners hear every sign-in Spring Security checks. */
	@Bean
	SignInLockout signInLockout() {
		return new SignInLockout(Clock.systemUTC());
	}

	/** Counts public requests and downloads per address (in memory; a restart clears the counts). */
	@Bean
	RateLimiter rateLimiter() {
		return new RateLimiter(Clock.systemUTC());
	}

	/** The uptime monitor's attack check at /actuator/attacks: red for 15 minutes after a block or a flood. */
	@Bean
	AttackCheck attackCheck(SignInLockout lockout, RateLimiter limiter) {
		return new AttackCheck(lockout, limiter, Clock.systemUTC());
	}

	/** Encodes admin passwords as {bcrypt}$2a$...; also reads older encodings. */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}
}
