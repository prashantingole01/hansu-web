package com.hansucontrols.service.account;

import com.hansucontrols.service.account.AccountDtos.Account;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminAccountController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class AdminAccountControllerTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	AdminAccountService service;

	static MockHttpServletRequestBuilder change(String body) {
		return put("/api/admin/account/password").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void requiresLoginAndTheScriptHeader() throws Exception {
		mvc.perform(get("/api/admin/account")).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/admin/account/password").with(httpBasic("admin", "test-pass"))
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
		verifyNoInteractions(service);
	}

	@Test
	void readsTheSignedInAccount() throws Exception {
		given(service.get("admin")).willReturn(new Account("admin", LocalDateTime.of(2026, 12, 24, 10, 0)));

		mvc.perform(get("/api/admin/account").with(httpBasic("admin", "test-pass")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("admin"));
	}

	@Test
	void changesThePasswordOfTheSignedInAdmin() throws Exception {
		given(service.changePassword("admin", "test-pass", "correct horse battery")).willReturn(new Account("admin", null));

		mvc.perform(change("{\"currentPassword\": \"test-pass\", \"newPassword\": \"correct horse battery\"}"))
				.andExpect(status().isOk());
		verify(service).changePassword("admin", "test-pass", "correct horse battery");
	}

	@Test
	void newPasswordMustBe12To64Characters() throws Exception {
		mvc.perform(change("{\"currentPassword\": \"test-pass\", \"newPassword\": \"short pass1\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.newPassword").value("must be 12 to 64 characters long"));
		mvc.perform(change("{\"currentPassword\": \"\", \"newPassword\": \"" + "x".repeat(65) + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.currentPassword").value("enter your current password"))
				.andExpect(jsonPath("$.errors.newPassword").exists());
		verifyNoInteractions(service);
	}

	@Test
	void wrongCurrentPasswordIs400OnThatField() throws Exception {
		given(service.changePassword(anyString(), anyString(), anyString()))
				.willThrow(new InvalidFieldException("currentPassword", "The current password is wrong."));

		mvc.perform(change("{\"currentPassword\": \"guess\", \"newPassword\": \"correct horse battery\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.currentPassword").value("The current password is wrong."));
	}
}
