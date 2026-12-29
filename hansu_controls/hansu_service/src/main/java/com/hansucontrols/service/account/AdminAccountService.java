package com.hansucontrols.service.account;

import com.hansucontrols.service.account.AccountDtos.Account;
import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.config.InvalidFieldException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The signed-in admin's account: reading it and changing its password. */
@Service
@Transactional
public class AdminAccountService {

	private final AdminUserRepository users;
	private final PasswordEncoder encoder;

	public AdminAccountService(AdminUserRepository users, PasswordEncoder encoder) {
		this.users = users;
		this.encoder = encoder;
	}

	@Transactional(readOnly = true)
	public Account get(String username) {
		return Account.from(load(username));
	}

	/**
	 * Changes the password after checking the current one. The new one must differ from the current one and meet
	 * {@link PasswordRules}, the same rules as the first password; the request's validation checks its length first.
	 */
	public Account changePassword(String username, String currentPassword, String newPassword) {
		AdminUser user = load(username);
		if (!encoder.matches(currentPassword, user.getPasswordHash())) {
			throw new InvalidFieldException("currentPassword", "The current password is wrong.");
		}
		if (newPassword.equals(currentPassword)) {
			throw new InvalidFieldException("newPassword", "The new password must be different from the current one.");
		}
		PasswordRules.problem(newPassword, username).ifPresent(problem -> {
			throw new InvalidFieldException("newPassword", "The new password is too weak: " + problem + ".");
		});
		user.setPasswordHash(encoder.encode(newPassword));
		users.flush();
		AdminAudit.record("changed the admin password");
		return Account.from(user);
	}

	private AdminUser load(String username) {
		return users.findByUsername(username)
				.orElseThrow(() -> new IllegalStateException("Signed in as " + username + ", but there is no such admin user"));
	}
}
