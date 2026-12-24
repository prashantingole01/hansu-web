package com.example.store.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

	/**
	 * Public: reading the catalogue list and its PDFs (plus the parked product catalogue).
	 * Admin: everything under /api/admin (HTTP Basic).
	 * <p>
	 * CSRF: sessions are stateless, and writes to /api must carry the header
	 * "X-Requested-With: XMLHttpRequest". A cross-site page cannot add a custom header without
	 * a CORS preflight, and no CORS origins are allowed, so a forged form post (including a
	 * multipart file upload) is refused with 403. API clients such as curl just add the header.
	 */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		return http
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.GET, "/api/catalogues", "/api/catalogues/**", "/api/files/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**").permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/actuator/health", "/error").permitAll()
						.anyRequest().authenticated())
				.httpBasic(Customizer.withDefaults())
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

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	/**
	 * The single admin account, from app.admin.username / app.admin.password.
	 * The password may be plain text (hashed at startup) or an encoded value such as {bcrypt}$2a$...
	 * There is no default password: the app will not start without one.
	 */
	@Bean
	UserDetailsService users(
			@Value("${app.admin.username:admin}") String username,
			@Value("${app.admin.password}") String password,
			PasswordEncoder encoder) {
		String encoded = password.startsWith("{") ? password : encoder.encode(password);
		return new InMemoryUserDetailsManager(
				User.withUsername(username).password(encoded).roles("ADMIN").build());
	}
}
