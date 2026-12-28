package com.hansucontrols.service.config;

import com.hansucontrols.service.config.WebsiteConfig.PageAddressResolver;
import com.hansucontrols.service.site.CompanyService;
import com.hansucontrols.service.site.ProductPhotoService;
import com.hansucontrols.service.site.SiteController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Clean page addresses, served from the test copy of the built website in src/test/resources/static.
 * SiteController is there only so the slice has one real API endpoint next to the website.
 */
@WebMvcTest(SiteController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
@TestPropertySource(properties = "spring.web.resources.add-mappings=false")
class WebsiteConfigTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CompanyService company;

	@MockitoBean
	ProductPhotoService photos;

	@Test
	void pageAddressesGetTheWebsiteWithoutSignIn() throws Exception {
		// Spring Boot's welcome page forwards / to index.html, which the handler below then serves.
		mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
		for (String page : new String[] {"/catalogues", "/catalogues/", "/admin", "/admin/photos/3", "/no-such-page"}) {
			mvc.perform(get(page))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("test site")))
					.andExpect(header().string("Cache-Control", "no-cache"));
		}
	}

	@Test
	void pagesAndApiCallsGetTheSecurityPolicy() throws Exception {
		for (String address : new String[] {"/catalogues", "/admin/photos/3", "/assets/app-abc123.js", "/api/site-typo"}) {
			mvc.perform(get(address).with(httpBasic("admin", "test-pass")))
					.andExpect(header().string("Content-Security-Policy", SecurityConfig.CONTENT_SECURITY_POLICY))
					.andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
					.andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
		}
		assertThat(SecurityConfig.CONTENT_SECURITY_POLICY).contains("default-src 'self'", "object-src 'none'", "frame-ancestors 'self'");
	}

	@Test
	void filesAreServedAndHashedAssetsCachedForAYear() throws Exception {
		mvc.perform(get("/logo.png")).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-cache"));
		mvc.perform(get("/assets/app-abc123.js"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
	}

	@Test
	void missingFilesAndUnknownApiCallsAre404NotThePage() throws Exception {
		mvc.perform(get("/missing.png")).andExpect(status().isNotFound());
		mvc.perform(get("/assets/gone-123.js")).andExpect(status().isNotFound());
		mvc.perform(get("/api/site-typo").with(httpBasic("admin", "test-pass"))).andExpect(status().isNotFound());
		mvc.perform(get("/api/site-typo")).andExpect(status().isUnauthorized()); // unknown API addresses need sign-in
	}

	@Test
	void apiStaysProtectedAndPagesAcceptNoWrites() throws Exception {
		mvc.perform(get("/api/admin/nothing")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/private")).andExpect(status().isUnauthorized());
		mvc.perform(post("/catalogues")).andExpect(status().isForbidden());
	}

	@Test
	void whatCountsAsAPageAddress() {
		assertThat(PageAddressResolver.isPageAddress("catalogues")).isTrue();
		assertThat(PageAddressResolver.isPageAddress("admin/photos/new/3")).isTrue();
		assertThat(PageAddressResolver.isPageAddress("")).isTrue();
		assertThat(PageAddressResolver.isPageAddress("api/site")).isFalse();
		assertThat(PageAddressResolver.isPageAddress("actuator/env")).isFalse();
		assertThat(PageAddressResolver.isPageAddress("products/flp-break-glass.webp")).isFalse();
	}
}
