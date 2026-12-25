package com.example.store.account;

import com.example.store.account.AccountDtos.Account;
import com.example.store.config.InvalidFieldException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** The signed-in admin's account: reading it and changing its password. */
@Service
@Transactional
public class AdminAccountService {

	/** bcrypt ignores (newer Spring Security versions refuse) anything past 72 bytes. */
	static final int MAX_PASSWORD_BYTES = 72;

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
	 * Changes the password after checking the current one. The new one must differ from the current one and from
	 * the username; its length is checked by the request's validation.
	 */
	public Account changePassword(String username, String currentPassword, String newPassword) {
		AdminUser user = load(username);
		if (!encoder.matches(currentPassword, user.getPasswordHash())) {
			throw new InvalidFieldException("currentPassword", "The current password is wrong.");
		}
		if (newPassword.equals(currentPassword)) {
			throw new InvalidFieldException("newPassword", "The new password must be different from the current one.");
		}
		if (newPassword.toLowerCase(Locale.ROOT).contains(username.toLowerCase(Locale.ROOT))) {
			throw new InvalidFieldException("newPassword", "The new password must not contain the username.");
		}
		if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new InvalidFieldException("newPassword", "The new password is too long. Use fewer special characters.");
		}
		user.setPasswordHash(encoder.encode(newPassword));
		users.flush();
		return Account.from(user);
	}

	private AdminUser load(String username) {
		return users.findByUsername(username)
				.orElseThrow(() -> new IllegalStateException("Signed in as " + username + ", but there is no such admin user"));
	}
}
