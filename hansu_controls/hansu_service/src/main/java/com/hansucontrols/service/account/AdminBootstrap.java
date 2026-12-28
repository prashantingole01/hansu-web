package com.hansucontrols.service.account;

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
 * ADMIN_PASSWORD), and refuses to start if the password breaks {@link PasswordRules} (dev switches the check off with
 * app.admin.check-password-strength=false). Once an admin user exists these settings are ignored. To change or reset
 * the password, delete the row from admin_users and restart with a new ADMIN_PASSWORD.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	private final AdminUserRepository users;
	private final PasswordEncoder encoder;
	private final String username;
	private final String password;
	private final boolean checkStrength;

	public AdminBootstrap(AdminUserRepository users, PasswordEncoder encoder,
			@Value("${app.admin.username:admin}") String username,
			@Value("${app.admin.password:}") String password,
			@Value("${app.admin.check-password-strength:true}") boolean checkStrength) {
		this.users = users;
		this.encoder = encoder;
		this.username = username;
		this.password = password;
		this.checkStrength = checkStrength;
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
		// An already encoded value ({bcrypt}$2a$...) is stored as it is; its strength can't be checked.
		boolean encoded = password.startsWith("{");
		if (encoded) {
			log.info("ADMIN_PASSWORD is already encoded, so its strength can't be checked.");
		} else if (checkStrength) {
			PasswordRules.problem(password, username).ifPresent(problem -> {
				throw new IllegalStateException("ADMIN_PASSWORD is too weak: " + problem + ". Set a stronger one ("
						+ PasswordRules.SUMMARY + ") and start again.");
			});
		}
		users.saveAndFlush(new AdminUser(username, encoded ? password : encoder.encode(password)));
		log.info("Created the admin user '{}' from ADMIN_PASSWORD. To change the password later, delete the admin_users "
				+ "row and restart with a new ADMIN_PASSWORD.", username);
	}
}
