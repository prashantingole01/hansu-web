package com.hansucontrols.service.config;

import com.hansucontrols.service.catalogue.AdminCatalogueController;
import com.hansucontrols.service.catalogue.CatalogueService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The lockout through the real security setup: Spring Security's sign-in events feed the count, and the filter
 * refuses blocked addresses. The test context is shared with other admin tests, so each test uses its own address.
 */
@WebMvcTest(AdminCatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class SignInLockoutWebTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CatalogueService service;

	ResultActions list(String address, String password) throws Exception {
		return mvc.perform(get("/api/admin/catalogues").with(httpBasic("admin", password)).with(r -> {
			r.setRemoteAddr(address);
			return r;
		}));
	}

	@Test
	void fiveWrongPasswordsBlockTheAddressEvenWithTheRightOne() throws Exception {
		String bot = "203.0.113.7";
		for (int i = 0; i < 5; i++) {
			list(bot, "guess" + i).andExpect(status().isUnauthorized());
		}

		list(bot, "test-pass")
				.andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "900"))
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.detail").value("Too many wrong passwords. Try again in 15 minutes."));
		verify(service, never()).list();

		// Other addresses, and requests without a password from the blocked one, are unaffected.
		given(service.list()).willReturn(List.of());
		list("203.0.113.8", "test-pass").andExpect(status().isOk());
		mvc.perform(get("/api/admin/catalogues").with(r -> {
			r.setRemoteAddr(bot);
			return r;
		})).andExpect(status().isUnauthorized());
	}

	@Test
	void aRightPasswordClearsTheCount() throws Exception {
		String admin = "203.0.113.9";
		given(service.list()).willReturn(List.of());
		for (int i = 0; i < 4; i++) {
			list(admin, "typo" + i).andExpect(status().isUnauthorized());
		}
		list(admin, "test-pass").andExpect(status().isOk());

		for (int i = 0; i < 4; i++) {
			list(admin, "typo" + i).andExpect(status().isUnauthorized());
		}
		list(admin, "test-pass").andExpect(status().isOk());
	}
}
