package com.hansucontrols.service.account;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Admin sign-in (HTTP Basic on /api/admin/**, see SecurityConfig) checks passwords against the admin_users table. */
@Service
public class AdminUserDetailsService implements UserDetailsService {

	private final AdminUserRepository users;

	public AdminUserDetailsService(AdminUserRepository users) {
		this.users = users;
	}

	@Override
	public UserDetails loadUserByUsername(String username) {
		AdminUser user = users.findByUsername(username)
				.orElseThrow(() -> new UsernameNotFoundException("No admin user " + username));
		return User.withUsername(user.getUsername()).password(user.getPasswordHash()).roles("ADMIN").build();
	}
}
