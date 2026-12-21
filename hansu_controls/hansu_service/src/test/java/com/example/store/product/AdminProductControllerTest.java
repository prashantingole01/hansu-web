package com.example.store.product;

import com.example.store.config.SecurityConfig;
import com.example.store.product.AdminProductDtos.AdminProduct;
import com.example.store.product.AdminProductDtos.ProductRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminProductController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"app.admin.username=admin", "app.admin.password=test-pass"})
class AdminProductControllerTest {

	static final String VALID = """
			{
			  "code": "PN-100", "name": "Pin", "material": "EN8 Steel",
			  "datasheetUrl": "/api/files/datasheets/00000000-0000-0000-0000-000000000000.pdf",
			  "drawingUrl": "https://example.com/pin.pdf"
			}
			""";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	AdminProductService service;

	static AdminProduct saved(String code) {
		return new AdminProduct(code, "Pin", "EN8 Steel", null, null, null, null, true, null);
	}

	@Test
	void requiresLogin() throws Exception {
		mvc.perform(get("/api/admin/products")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/admin/products").header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isUnauthorized());
		verifyNoInteractions(service);
	}

	@Test
	void rejectsWrongPassword() throws Exception {
		mvc.perform(get("/api/admin/products").with(httpBasic("admin", "nope")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void createReturns201WithLocation() throws Exception {
		given(service.create(any())).willReturn(saved("PN-100"));

		mvc.perform(post("/api/admin/products").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/admin/products/PN-100"))
				.andExpect(jsonPath("$.code").value("PN-100"))
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void invalidBodyListsFieldErrors() throws Exception {
		String bad = """
				{"code": "has space", "name": "", "material": "Steel",
				 "datasheetUrl": "javascript:alert(1)", "drawingUrl": "file:///etc/passwd"}
				""";

		mvc.perform(post("/api/admin/products").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(bad))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.code").exists())
				.andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.datasheetUrl").value("must be an uploaded file or a link starting with http:// or https://"))
				.andExpect(jsonPath("$.errors.drawingUrl").exists());
		verifyNoInteractions(service);
	}

	@Test
	void duplicateCodeIs409() throws Exception {
		given(service.create(any())).willThrow(new DuplicateProductException("code", "A product with code PN-100 already exists"));

		mvc.perform(post("/api/admin/products").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.errors.code").value("A product with code PN-100 already exists"));
	}

	@Test
	void writesWithoutScriptHeaderAreRefused() throws Exception {
		// What a forged cross-site form post looks like, even with valid credentials.
		mvc.perform(post("/api/admin/products").with(httpBasic("admin", "test-pass"))
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isForbidden());
		verifyNoInteractions(service);
	}

	@Test
	void formPostsAreRefused() throws Exception {
		mvc.perform(post("/api/admin/products").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_FORM_URLENCODED).content("code=X"))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(service);
	}

	@Test
	void updateUnknownCodeIs404() throws Exception {
		given(service.update(eq("NOPE"), any(ProductRequest.class))).willReturn(Optional.empty());

		mvc.perform(put("/api/admin/products/NOPE").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isNotFound());
	}

	@Test
	void updateReturnsSavedProduct() throws Exception {
		given(service.update(eq("PN-100"), any(ProductRequest.class))).willReturn(Optional.of(saved("PN-100")));

		mvc.perform(put("/api/admin/products/PN-100").with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
						.contentType(MediaType.APPLICATION_JSON).content(VALID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("PN-100"));
	}
}
