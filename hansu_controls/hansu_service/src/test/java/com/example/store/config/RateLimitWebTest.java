package com.example.store.config;

import com.example.store.site.CompanyService;
import com.example.store.site.ProductPhotoService;
import com.example.store.site.SiteController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The rate limit in the real security chain. The same setup as WebsiteConfigTest, so the same Spring context and
 * RateLimiter: each test uses its own address, or 600 requests would block 127.0.0.1 for the other tests.
 */
@WebMvcTest(SiteController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
@TestPropertySource(properties = "spring.web.resources.add-mappings=false")
class RateLimitWebTest {

	@Autowired
	MockMvc mvc;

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
		// The real clock keeps refilling (10 a second) while the requests go out, so count until the first refusal.
		int answered = 0;
		while (answered < 2000 && mvc.perform(from(bot, get("/catalogues"))).andReturn().getResponse().getStatus() == 200) {
			answered++;
		}
		assertThat(answered).isBetween(RateLimiter.REQUESTS_PER_MINUTE, 1999);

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
