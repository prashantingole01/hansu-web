package com.hansucontrols.service.account;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

class AdminBootstrapTest {

	AdminUserRepository users = mock(AdminUserRepository.class);
	PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

	AdminBootstrap bootstrap(String password, boolean checkStrength) {
		return new AdminBootstrap(users, encoder, "admin", password, checkStrength);
	}

	AdminUser saved() {
		ArgumentCaptor<AdminUser> user = ArgumentCaptor.forClass(AdminUser.class);
		verify(users).saveAndFlush(user.capture());
		return user.getValue();
	}

	@Test
	void aWeakPasswordStopsTheFirstStart() {
		assertThatThrownBy(() -> bootstrap("Hansu@2026!!xy", true).run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("ADMIN_PASSWORD is too weak: it contains the company name. Set a stronger one (12 to 64 "
						+ "characters, without the username or the company name, and not a common password) and start again.");
		assertThatThrownBy(() -> bootstrap("admin-dev", true).run(null))
				.hasMessageStartingWith("ADMIN_PASSWORD is too weak: it must be at least 12 characters long.");
		verify(users, never()).saveAndFlush(any());
	}

	@Test
	void aStrongPasswordCreatesTheAdminWithItsHash() {
		bootstrap("Rq7#mVt2@kPw9x", true).run(null);

		AdminUser user = saved();
		assertThat(user.getUsername()).isEqualTo("admin");
		assertThat(user.getPasswordHash()).startsWith("{bcrypt}");
		assertThat(encoder.matches("Rq7#mVt2@kPw9x", user.getPasswordHash())).isTrue();
	}

	@Test
	void devCanSwitchTheCheckOff() {
		bootstrap("admin-dev", false).run(null);

		assertThat(encoder.matches("admin-dev", saved().getPasswordHash())).isTrue();
	}

	@Test
	void anEncodedPasswordIsStoredAsItIsWithoutTheCheck() {
		String hash = encoder.encode("short");

		bootstrap(hash, true).run(null);

		assertThat(saved().getPasswordHash()).isEqualTo(hash);
	}

	@Test
	void nothingHappensOnceTheAdminExists() {
		given(users.count()).willReturn(1L);

		bootstrap("weak", true).run(null);
		bootstrap("", true).run(null);

		verify(users, never()).saveAndFlush(any());
	}

	@Test
	void noPasswordOnTheFirstStartStopsIt() {
		assertThatThrownBy(() -> bootstrap(" ", true).run(null)).hasMessageStartingWith("There is no admin user yet.");
	}
}
