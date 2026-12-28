package com.hansucontrols.service.account;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Request and response shapes of /api/admin/account. */
public final class AccountDtos {

	private AccountDtos() {
	}

	/** Minimum length of a new password (decided 2026-12-24). No rules about digits or symbols, as NIST advises. */
	public static final int MIN_PASSWORD_LENGTH = PasswordRules.MIN_LENGTH;
	/** Maximum length; PasswordRules also caps passwords at bcrypt's 72 bytes. */
	public static final int MAX_PASSWORD_LENGTH = PasswordRules.MAX_LENGTH;

	public record Account(String username, LocalDateTime passwordChangedAt) {

		static Account from(AdminUser u) {
			return new Account(u.getUsername(), u.getPasswordChangedAt());
		}
	}

	/** Body of PUT /api/admin/account/password. */
	public record PasswordChange(
			@NotEmpty(message = "enter your current password") String currentPassword,
			@NotEmpty(message = "enter a new password")
			@Size(min = MIN_PASSWORD_LENGTH, max = MAX_PASSWORD_LENGTH,
					message = "must be " + MIN_PASSWORD_LENGTH + " to " + MAX_PASSWORD_LENGTH + " characters long")
			String newPassword) {
	}
}
