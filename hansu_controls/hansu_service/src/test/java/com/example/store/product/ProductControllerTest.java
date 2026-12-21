package com.example.store.product;

import com.example.store.config.SecurityConfig;
import com.example.store.product.ProductDtos.ProductDetail;
import com.example.store.product.ProductDtos.ProductSummary;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = "app.admin.password=test-pass")
class ProductControllerTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	ProductService service;

	@Test
	void listIsPublicAndPassesFilters() throws Exception {
		given(service.filter("EN8 Steel", "Ground shaft"))
				.willReturn(List.of(new ProductSummary("SH-1020", "Drive Shaft Ø20", "EN8 Steel", "Ground shaft")));

		mvc.perform(get("/api/products").param("material", "EN8 Steel").param("description", "Ground shaft"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("SH-1020"))
				.andExpect(jsonPath("$[0].material").value("EN8 Steel"));
	}

	@Test
	void detailIncludesFileLinks() throws Exception {
		var detail = new ProductDetail("SH-1020", "Drive Shaft Ø20", "EN8 Steel", "Ground shaft",
				"/api/files/datasheets/a.pdf", null);
		given(service.findByCode("SH-1020")).willReturn(Optional.of(detail));

		mvc.perform(get("/api/products/SH-1020"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.datasheetUrl").value("/api/files/datasheets/a.pdf"))
				.andExpect(jsonPath("$.drawingUrl").doesNotExist());
	}

	@Test
	void descriptionsNarrowByMaterial() throws Exception {
		given(service.descriptions("PTFE")).willReturn(List.of("Gasket seal"));

		mvc.perform(get("/api/products/descriptions").param("material", "PTFE"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0]").value("Gasket seal"));
	}

	@Test
	void unknownCodeIs404() throws Exception {
		given(service.findByCode("NOPE")).willReturn(Optional.empty());

		mvc.perform(get("/api/products/NOPE")).andExpect(status().isNotFound());
	}

	@Test
	void otherEndpointsStillRequireLogin() throws Exception {
		mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
	}

	@Test
	void anonymousWritesAreRejected() throws Exception {
		mvc.perform(post("/api/products")).andExpect(status().isForbidden());
		mvc.perform(post("/api/products").header("X-Requested-With", "XMLHttpRequest")).andExpect(status().isUnauthorized());
	}
}
