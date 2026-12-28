package com.hansucontrols.service.account;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What a strong admin password is: 12 to 64 characters (at most 72 bytes, bcrypt's limit), without the username or
 * the company name, and not on the list of common passwords in common-passwords.txt.
 */
public final class PasswordRules {

	public static final int MIN_LENGTH = 12;
	public static final int MAX_LENGTH = 64;

	/** The rules in one sentence, for messages. */
	public static final String SUMMARY = "12 to 64 characters, without the username or the company name, and not a common password";

	/** bcrypt reads only the first 72 bytes, and Spring Security refuses longer passwords. */
	static final int MAX_BYTES = 72;

	/** Bots aimed at a company try its name first, e.g. "Hansu@2026!!". */
	static final List<String> COMPANY_WORDS = List.of("hansu");

	/** Next to this class in the resources: common passwords of 12 to 64 characters, lowercased. */
	static final String COMMON_PASSWORDS = "common-passwords.txt";

	private PasswordRules() {
	}

	/** Why the password is too weak, e.g. "it contains the company name"; empty when it is strong enough. */
	public static Optional<String> problem(String password, String username) {
		if (password.length() < MIN_LENGTH) {
			return Optional.of("it must be at least " + MIN_LENGTH + " characters long");
		}
		if (password.length() > MAX_LENGTH) {
			return Optional.of("it must be at most " + MAX_LENGTH + " characters long");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
			return Optional.of("it is too long for its special characters; use fewer of them");
		}
		String lower = password.toLowerCase(Locale.ROOT);
		if (!username.isBlank() && lower.contains(username.toLowerCase(Locale.ROOT))) {
			return Optional.of("it contains the username");
		}
		if (COMPANY_WORDS.stream().anyMatch(lower::contains)) {
			return Optional.of("it contains the company name");
		}
		if (isCommon(lower)) {
			return Optional.of("it is on a list of common passwords");
		}
		return Optional.empty();
	}

	/** Reads the list line by line, so its 46,000 entries are never all held in memory. */
	static boolean isCommon(String lowercased) {
		try (InputStream in = PasswordRules.class.getResourceAsStream(COMMON_PASSWORDS)) {
			if (in == null) {
				throw new IllegalStateException(COMMON_PASSWORDS + " is missing from the app");
			}
			BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			for (String line = lines.readLine(); line != null; line = lines.readLine()) {
				if (line.equals(lowercased) && !line.startsWith("#")) {
					return true;
				}
			}
			return false;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
