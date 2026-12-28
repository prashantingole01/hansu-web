package com.hansucontrols.service.config;

import com.hansucontrols.service.site.CompanyService;
import com.hansucontrols.service.site.ProductPhotoService;
import com.hansucontrols.service.site.SiteController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The rate limit in the real security chain. Its RateLimiter runs on a clock that doesn't move, so nothing refills
 * between requests and the counts are exact (on the real clock a slow moment let a refused address back in). That
 * gives this class its own Spring context; it still uses its own addresses, in case more tests join it.
 */
@WebMvcTest(SiteController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
@TestPropertySource(properties = "spring.web.resources.add-mappings=false")
class RateLimitWebTest {

	@Autowired
	MockMvc mvc;

	@TestBean
	RateLimiter rateLimiter;

	static RateLimiter rateLimiter() {
		return new RateLimiter(new SignInLockoutTest.TestClock());
	}

	@MockitoBean
	CompanyService company;

	@MockitoBean
	ProductPhotoService photos;

	static MockHttpServletRequestBuilder from(String address, MockHttpServletRequestBuilder request) {
		return request.with(r -> {
			r.setRemoteAddr(address);
			return r;
		});
	}

	@Test
	void aFloodFromOneAddressIsRefusedWithTheSecurityHeaders() throws Exception {
		String bot = "198.51.100.61";
		int answered = 0;
		while (answered < 2000 && mvc.perform(from(bot, get("/catalogues"))).andReturn().getResponse().getStatus() == 200) {
			answered++;
		}
		assertThat(answered).isEqualTo(RateLimiter.REQUESTS_PER_MINUTE);

		mvc.perform(from(bot, get("/catalogues")))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(RateLimitFilter.MESSAGE)))
				.andExpect(header().string("Content-Security-Policy", SecurityConfig.CONTENT_SECURITY_POLICY))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"));
		mvc.perform(from(bot, get("/api/site-typo")))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.detail").value(RateLimitFilter.MESSAGE));

		// The admin API isn't counted: still answered (404 here, as this test slice has no admin controllers).
		mvc.perform(from(bot, get("/api/admin/nothing")).with(httpBasic("admin", "test-pass"))).andExpect(status().isNotFound());
		// Other visitors are unaffected.
		mvc.perform(from("198.51.100.62", get("/catalogues"))).andExpect(status().isOk());
	}
}
