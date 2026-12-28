package com.hansucontrols.service.account;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordRulesTest {

	static String problem(String password) {
		return PasswordRules.problem(password, "admin").orElse(null);
	}

	@Test
	void aLongRandomPasswordIsStrong() {
		assertThat(problem("Rq7#mVt2@kPw9x")).isNull();
		assertThat(problem("correct horse battery staple")).isNull();
	}

	@Test
	void lengthIs12To64Characters() {
		assertThat(problem("Rq7#mVt2@kP")).isEqualTo("it must be at least 12 characters long");
		assertThat(problem("Rq7#mVt2@kPw")).isNull();
		assertThat(problem("x7".repeat(32))).isNull();
		assertThat(problem("x7".repeat(32) + "q")).isEqualTo("it must be at most 64 characters long");
	}

	@Test
	void moreThan72BytesIsTooLongForBcrypt() {
		// 30 characters, but "₹" takes 3 bytes in UTF-8: 25 × 3 + 5 = 80 bytes.
		assertThat(problem("₹".repeat(25) + "Rq7#m")).isEqualTo("it is too long for its special characters; use fewer of them");
	}

	@Test
	void theUsernameAndTheCompanyNameAreRefusedInAnyCase() {
		assertThat(problem("MyAdminPass#2026")).isEqualTo("it contains the username");
		assertThat(PasswordRules.problem("site-ops-k7-Rq7#m", "site-ops-k7")).hasValue("it contains the username");
		assertThat(problem("Hansu@2026!!xy")).isEqualTo("it contains the company name");
		assertThat(problem("weloveHANSUcontrols")).isEqualTo("it contains the company name");
	}

	@Test
	void commonPasswordsAreRefusedInAnyCase() {
		assertThat(problem("password1234")).isEqualTo("it is on a list of common passwords");
		assertThat(problem("Password1234")).isEqualTo("it is on a list of common passwords");
		assertThat(problem("qwertyuiop12")).isEqualTo("it is on a list of common passwords");
		assertThat(problem("123456789012")).isEqualTo("it is on a list of common passwords");
	}

	@Test
	void theListsHeaderIsNotAPassword() {
		assertThat(PasswordRules.isCommon("# mit license")).isFalse();
	}
}
