package com.hansucontrols.service.config;

import com.hansucontrols.service.catalogue.AdminCatalogueController;
import com.hansucontrols.service.catalogue.CatalogueService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The overall pause through the real security setup. Its own SignInLockout (on a clock that doesn't move) gives it its
 * own Spring context: the pause would otherwise stop the admin tests that share one.
 */
@WebMvcTest(AdminCatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class SignInPauseWebTest {

	@TestBean
	SignInLockout signInLockout;

	static SignInLockout signInLockout() {
		return new SignInLockout(new SignInLockoutTest.TestClock());
	}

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
	void aBotnetPausesSignInButNotForTheAdminsKnownAddress() throws Exception {
		given(service.list()).willReturn(List.of());
		String office = "198.51.100.20";
		list(office, "test-pass").andExpect(status().isOk()); // the admin worked here before the attack

		for (int i = 0; i < SignInLockout.MAX_FAILURES_OVERALL; i++) {
			list("10.9.0." + i, "guess" + i).andExpect(status().isUnauthorized());
		}

		// Even the right password from a new address waits, so a botnet can't keep guessing.
		list("10.9.1.1", "test-pass")
				.andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "3600"))
				.andExpect(jsonPath("$.detail").value("Sign-in is paused for security. Try again in 60 minutes."));
		list(office, "test-pass").andExpect(status().isOk());

		// Requests without a password (the website) are never paused.
		mvc.perform(get("/api/admin/catalogues").with(r -> {
			r.setRemoteAddr("10.9.1.1");
			return r;
		})).andExpect(status().isUnauthorized());
	}
}
