package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogue;
import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueRequest;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminCatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class AdminCatalogueControllerTest {

	static final String FILE = "/api/files/catalogues/0a1b2c3d-0000-4000-8000-00000000abcd.pdf";
	static final String VALID = "{\"title\": \"Flameproof Junction Box\", \"fileUrl\": \"" + FILE + "\"}";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CatalogueService service;

	static AdminCatalogue saved(long id) {
		return new AdminCatalogue(id, "Flameproof Junction Box", FILE, "/api/catalogues/" + id + "/Flameproof-Junction-Box.pdf", 1234, null);
	}

	/** Signed in as admin, sent by the admin page's script. */
	static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req) {
		return req.with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest");
	}

	static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String body) {
		return admin(req).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void everyEndpointRequiresLogin() throws Exception {
		mvc.perform(get("/api/admin/catalogues")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/catalogues/1")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/admin/catalogues").header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isUnauthorized());
		mvc.perform(delete("/api/admin/catalogues/1").header("X-Requested-With", "XMLHttpRequest"))
				.andExpect(status().isUnauthorized());
		mvc.perform(put("/api/admin/catalogues/order").header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content("{\"ids\": [1]}")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/catalogues").with(httpBasic("admin", "wrong"))).andExpect(status().isUnauthorized());
		verifyNoInteractions(service);
	}

	@Test
	void writesWithoutScriptHeaderAreRefused() throws Exception {
		// What a forged cross-site request looks like, even with valid credentials.
		mvc.perform(delete("/api/admin/catalogues/1").with(httpBasic("admin", "test-pass"))).andExpect(status().isForbidden());
		mvc.perform(post("/api/admin/catalogues").with(httpBasic("admin", "test-pass"))
				.contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isForbidden());
		verifyNoInteractions(service);
	}

	@Test
	void listsInPageOrder() throws Exception {
		given(service.list()).willReturn(List.of(saved(2), saved(1)));

		mvc.perform(admin(get("/api/admin/catalogues")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.catalogues[0].id").value(2))
				.andExpect(jsonPath("$.catalogues[0].fileUrl").value(FILE))
				.andExpect(jsonPath("$.catalogues[0].sizeBytes").value(1234))
				.andExpect(jsonPath("$.catalogues[1].id").value(1))
				.andExpect(jsonPath("$.maxCatalogues").value(30));
	}

	@Test
	void createReturns201WithLocation() throws Exception {
		given(service.create(any())).willReturn(saved(7));

		mvc.perform(json(post("/api/admin/catalogues"), VALID))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/admin/catalogues/7"))
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.publicUrl").value("/api/catalogues/7/Flameproof-Junction-Box.pdf"));
	}

	@Test
	void invalidBodyListsFieldErrors() throws Exception {
		String[] badFiles = {
				"/api/files/logos/0a1b2c3d-0000-4000-8000-00000000abcd.pdf", // another kind's folder
				"/api/files/catalogues/0a1b2c3d-0000-4000-8000-00000000abcd.png",
				"https://example.com/catalogue.pdf",
				"javascript:alert(1)",
		};
		for (String file : badFiles) {
			mvc.perform(json(post("/api/admin/catalogues"), "{\"title\": \" \", \"fileUrl\": \"" + file + "\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.title").exists())
					.andExpect(jsonPath("$.errors.fileUrl").value("must be a PDF uploaded as a catalogue"));
		}
		mvc.perform(json(post("/api/admin/catalogues"), "{\"title\": \"" + "x".repeat(201) + "\", \"fileUrl\": \"" + FILE + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.title").exists());
		for (String twoLines : new String[] {"Line one\\nLine two", "Line one\\r\\nSet-Cookie: x=1"}) {
			mvc.perform(json(post("/api/admin/catalogues"), "{\"title\": \"" + twoLines + "\", \"fileUrl\": \"" + FILE + "\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.title").value("must be on one line"));
		}
		verifyNoInteractions(service);
	}

	@Test
	void missingUploadIs400OnFileUrl() throws Exception {
		given(service.create(any())).willThrow(new InvalidFieldException("fileUrl", "The uploaded PDF wasn't found. Upload it again."));

		mvc.perform(json(post("/api/admin/catalogues"), VALID))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.fileUrl").value("The uploaded PDF wasn't found. Upload it again."));
	}

	@Test
	void aFullListIs409WithTheReason() throws Exception {
		given(service.create(any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT,
				"There are already 30 catalogues, the most the list can hold. Delete one first."));

		mvc.perform(json(post("/api/admin/catalogues"), VALID))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("There are already 30 catalogues, the most the list can hold. Delete one first."));
	}

	@Test
	void formPostsAreRefused() throws Exception {
		mvc.perform(admin(post("/api/admin/catalogues")).contentType(MediaType.APPLICATION_FORM_URLENCODED).content("title=X"))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(service);
	}

	@Test
	void updateAndDelete() throws Exception {
		given(service.update(eq(3L), any(CatalogueRequest.class))).willReturn(Optional.of(saved(3)));
		given(service.update(eq(99L), any(CatalogueRequest.class))).willReturn(Optional.empty());
		given(service.delete(3)).willReturn(true);
		given(service.delete(99)).willReturn(false);

		mvc.perform(json(put("/api/admin/catalogues/3"), VALID)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(3));
		mvc.perform(json(put("/api/admin/catalogues/99"), VALID)).andExpect(status().isNotFound());
		mvc.perform(admin(delete("/api/admin/catalogues/3"))).andExpect(status().isNoContent());
		mvc.perform(admin(delete("/api/admin/catalogues/99"))).andExpect(status().isNotFound());
		mvc.perform(admin(get("/api/admin/catalogues/99"))).andExpect(status().isNotFound());
	}

	@Test
	void reorder() throws Exception {
		given(service.reorder(List.of(2L, 1L))).willReturn(List.of(saved(2), saved(1)));

		mvc.perform(json(put("/api/admin/catalogues/order"), "{\"ids\": [2, 1]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(2));
		verify(service).reorder(List.of(2L, 1L));

		mvc.perform(json(put("/api/admin/catalogues/order"), "{}")).andExpect(status().isBadRequest());
	}

	@Test
	void reorderOfAStaleListIs409() throws Exception {
		given(service.reorder(any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "The catalogue list has changed"));

		mvc.perform(json(put("/api/admin/catalogues/order"), "{\"ids\": [1]}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("The catalogue list has changed"));
	}
}
