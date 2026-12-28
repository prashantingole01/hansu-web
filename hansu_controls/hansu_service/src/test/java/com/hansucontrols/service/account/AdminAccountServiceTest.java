package com.hansucontrols.service.account;

import com.hansucontrols.service.config.InvalidFieldException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

/** Password change and first-start rules with the real password encoder and a mocked database. */
class AdminAccountServiceTest {

	PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
	AdminUserRepository users = mock(AdminUserRepository.class);
	AdminAccountService service = new AdminAccountService(users, encoder);
	AdminUser admin;

	@BeforeEach
	void setUp() {
		admin = new AdminUser("admin", encoder.encode("old password 1"));
		given(users.findByUsername("admin")).willReturn(Optional.of(admin));
	}

	@Test
	void changesThePasswordAfterCheckingTheCurrentOne() throws Exception {
		LocalDateTime before = admin.getPasswordChangedAt();
		Thread.sleep(5);

		service.changePassword("admin", "old password 1", "correct horse battery");

		assertThat(admin.getPasswordHash()).startsWith("{bcrypt}");
		assertThat(encoder.matches("correct horse battery", admin.getPasswordHash())).isTrue();
		assertThat(encoder.matches("old password 1", admin.getPasswordHash())).isFalse();
		assertThat(admin.getPasswordChangedAt()).isAfter(before);
		verify(users).flush();
	}

	@Test
	void wrongCurrentPasswordChangesNothing() {
		String hash = admin.getPasswordHash();

		assertThatThrownBy(() -> service.changePassword("admin", "guess", "correct horse battery"))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("currentPassword"));
		assertThat(admin.getPasswordHash()).isEqualTo(hash);
	}

	@Test
	void newPasswordRules() {
		for (String bad : new String[] {"old password 1", "my admin password", "MyAdminPassword", "ü".repeat(37),
				"Hansu controls 2026", "Password1234"}) {
			assertThatThrownBy(() -> service.changePassword("admin", "old password 1", bad))
					.as(bad)
					.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("newPassword"));
		}
		assertThatThrownBy(() -> service.changePassword("admin", "old password 1", "Password1234"))
				.hasMessage("The new password is too weak: it is on a list of common passwords.");
	}

	// ---------- First start ----------

	@Test
	void firstStartCreatesTheAdminFromTheSettings() {
		given(users.count()).willReturn(0L);

		new AdminBootstrap(users, encoder, "hansu", "first password!", true).run(null);

		ArgumentCaptor<AdminUser> saved = ArgumentCaptor.forClass(AdminUser.class);
		verify(users).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getUsername()).isEqualTo("hansu");
		assertThat(encoder.matches("first password!", saved.getValue().getPasswordHash())).isTrue();
	}

	@Test
	void firstStartKeepsAnEncodedPasswordAsItIs() {
		given(users.count()).willReturn(0L);
		String hash = encoder.encode("from a hash");

		new AdminBootstrap(users, encoder, "admin", hash, true).run(null);

		ArgumentCaptor<AdminUser> saved = ArgumentCaptor.forClass(AdminUser.class);
		verify(users).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getPasswordHash()).isEqualTo(hash);
	}

	@Test
	void laterStartsIgnoreTheSettings() {
		given(users.count()).willReturn(1L);

		new AdminBootstrap(users, encoder, "admin", "some other password", true).run(null);
		new AdminBootstrap(users, encoder, "admin", "", true).run(null);

		verify(users, never()).saveAndFlush(any());
	}

	@Test
	void firstStartWithoutAPasswordStopsTheApp() {
		given(users.count()).willReturn(0L);

		assertThatThrownBy(() -> new AdminBootstrap(users, encoder, "admin", " ", true).run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("ADMIN_PASSWORD");
	}
}
