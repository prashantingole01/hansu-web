package com.hansucontrols.service.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

/** For controller tests: an admin (admin / test-pass) in memory, in place of the admin_users table. */
@TestConfiguration
public class TestAdminUser {

	@Bean
	UserDetailsService testAdminUsers(PasswordEncoder encoder) {
		return new InMemoryUserDetailsManager(User.withUsername("admin").password(encoder.encode("test-pass")).roles("ADMIN").build());
	}
}
