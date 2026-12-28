package com.hansucontrols.service.config;

import com.hansucontrols.service.catalogue.AdminCatalogueController;
import com.hansucontrols.service.catalogue.CatalogueService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.jackson.JacksonEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration;
import org.springframework.boot.health.autoconfigure.contributor.HealthContributorAutoConfiguration;
import org.springframework.boot.health.autoconfigure.registry.HealthContributorRegistryAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.actuate.endpoint.web.WebMvcHealthEndpointExtensionAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The attack check as the uptime monitor sees it: public, red after a block, and separate from /actuator/health.
 * The actuator set-up gives this class its own Spring context, so its lockout starts with no blocks.
 */
@WebMvcTest(AdminCatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
@ImportAutoConfiguration({EndpointAutoConfiguration.class, JacksonEndpointAutoConfiguration.class,
		WebEndpointAutoConfiguration.class, ManagementContextAutoConfiguration.class,
		HealthContributorAutoConfiguration.class, HealthContributorRegistryAutoConfiguration.class,
		HealthEndpointAutoConfiguration.class, WebMvcHealthEndpointExtensionAutoConfiguration.class})
class AttackCheckWebTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CatalogueService service;

	@Test
	void aBlockTurnsTheAttackCheckRedWhileTheSiteStaysUp() throws Exception {
		mvc.perform(get("/actuator/attacks"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLEAR"));

		String bot = "203.0.113.70";
		for (int i = 0; i < SignInLockout.MAX_FAILURES; i++) {
			mvc.perform(get("/api/admin/catalogues").with(httpBasic("admin", "guess" + i)).with(r -> {
				r.setRemoteAddr(bot);
				return r;
			})).andExpect(status().isUnauthorized());
		}

		// No password needed: the uptime monitor calls it like any visitor, and sees only the status.
		mvc.perform(get("/actuator/attacks"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().json("{\"status\":\"ATTACK\"}", org.springframework.test.json.JsonCompareMode.STRICT));
		// With the admin password, the times too; still no addresses.
		mvc.perform(get("/actuator/attacks").with(httpBasic("admin", "test-pass")))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value("ATTACK"))
				.andExpect(jsonPath("$.lastSignInBlock").exists())
				.andExpect(jsonPath("$.clearsAt").exists())
				.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(bot))));
		// A wrong password gets no further than anywhere else (and counts as a wrong password).
		mvc.perform(get("/actuator/attacks").with(httpBasic("admin", "guess")).with(r -> {
			r.setRemoteAddr("203.0.113.71");
			return r;
		})).andExpect(status().isUnauthorized());
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void nothingElseUnderActuatorIsReachable() throws Exception {
		for (String path : new String[] {"/actuator/env", "/actuator/beans", "/actuator/heapdump", "/actuator/loggers"}) {
			mvc.perform(get(path)).andExpect(status().isUnauthorized());
			mvc.perform(get(path).with(httpBasic("admin", "test-pass"))).andExpect(status().isNotFound());
		}
	}
}
