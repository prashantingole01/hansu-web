package com.example.store.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the admin user on the first start, from app.admin.username / app.admin.password (ADMIN_USERNAME /
 * ADMIN_PASSWORD). Once an admin user exists these settings are ignored: the password is changed from the admin
 * panel. To reset a forgotten password, delete the row from admin_users and restart with a new ADMIN_PASSWORD.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	private final AdminUserRepository users;
	private final PasswordEncoder encoder;
	private final String username;
	private final String password;

	public AdminBootstrap(AdminUserRepository users, PasswordEncoder encoder,
			@Value("${app.admin.username:admin}") String username,
			@Value("${app.admin.password:}") String password) {
		this.users = users;
		this.encoder = encoder;
		this.username = username;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (users.count() > 0) {
			return;
		}
		if (password.isBlank()) {
			throw new IllegalStateException("There is no admin user yet. Set ADMIN_PASSWORD (and optionally ADMIN_USERNAME) "
					+ "for the first start; the app creates the admin user from it.");
		}
		// An already encoded value ({bcrypt}$2a$...) is stored as it is.
		String hash = password.startsWith("{") ? password : encoder.encode(password);
		users.saveAndFlush(new AdminUser(username, hash));
		log.info("Created the admin user '{}' from ADMIN_PASSWORD. From now on, change the password in the admin panel.", username);
		if (!password.startsWith("{") && password.length() < AccountDtos.MIN_PASSWORD_LENGTH) {
			log.warn("The admin password is shorter than {} characters. Change it in the admin panel.", AccountDtos.MIN_PASSWORD_LENGTH);
		}
	}
}
