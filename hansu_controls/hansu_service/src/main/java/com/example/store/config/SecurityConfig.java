package com.example.store.config;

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

import java.time.Clock;

@Configuration
public class SecurityConfig {

	/**
	 * Public: the website itself (pages and their files, see WebsiteConfig), reading the site content (company
	 * details, home page photos), the catalogue list and its PDFs (plus the parked product catalogue).
	 * Admin: everything under /api/admin (HTTP Basic, checked against the admin_users table by
	 * account.AdminUserDetailsService). An address with too many wrong passwords is refused with 429 for a while
	 * (SignInLockout), before its password is checked.
	 * <p>
	 * CSRF: sessions are stateless, and writes to /api must carry the header
	 * "X-Requested-With: XMLHttpRequest". A cross-site page cannot add a custom header without
	 * a CORS preflight, and no CORS origins are allowed, so a forged form post (including a
	 * multipart file upload) is refused with 403. API clients such as curl just add the header.
	 */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, SignInLockout lockout) throws Exception {
		return http
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.GET, "/api/site", "/api/catalogues", "/api/catalogues/**", "/api/files/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**").permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/actuator/health", "/error").permitAll()
						.requestMatchers("/api/**", "/actuator/**").hasRole("ADMIN")
						// The website: every other GET is a page or one of its files.
						.requestMatchers(HttpMethod.GET, "/**").permitAll()
						.requestMatchers(HttpMethod.HEAD, "/**").permitAll()
						.anyRequest().denyAll())
				.httpBasic(Customizer.withDefaults())
				.addFilterBefore(new SignInLockoutFilter(lockout), BasicAuthenticationFilter.class)
				// The drawing page shows uploaded PDFs in an iframe on the same site.
				.headers(h -> h.frameOptions(f -> f.sameOrigin()))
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

	/** Encodes admin passwords as {bcrypt}$2a$...; also reads older encodings. */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}
}
