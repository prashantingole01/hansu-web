package com.hansucontrols.service.site;

import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import com.hansucontrols.service.site.SiteDtos.AdminCompany;
import com.hansucontrols.service.site.SiteDtos.AdminGroup;
import com.hansucontrols.service.site.SiteDtos.AdminPhoto;
import com.hansucontrols.service.site.SiteDtos.CompanyRequest;
import com.hansucontrols.service.site.SiteDtos.PhotoRequest;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AdminCompanyController.class, AdminProductPhotoController.class})
@Import({SecurityConfig.class, TestAdminUser.class})
class AdminSiteControllersTest {

	static final String COMPANY = """
			{"name": "Hansu Controls", "logoUrl": "/logo.png",
			 "address": ["Plot W-281, TTC Industrial Area", "Rabale MIDC, Navi Mumbai 400701"],
			 "shortAddress": "Rabale MIDC, Navi Mumbai",
			 "phones": ["98215 50302", "022-2769-1234"], "emails": ["hansucontrols@gmail.com"]}
			""";
	static final String PHOTO = "{\"groupId\": 1, \"name\": \"Flameproof Break Glass\", \"imageUrl\": \"/products/flp-break-glass.webp\"}";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CompanyService companyService;

	@MockitoBean
	ProductPhotoService photoService;

	static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req) {
		return req.with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest");
	}

	static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String body) {
		return admin(req).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	static AdminPhoto photo(long id) {
		return new AdminPhoto(id, 1, "Flameproof Break Glass", "/products/flp-break-glass.webp");
	}

	@Test
	void everyEndpointRequiresLogin() throws Exception {
		mvc.perform(get("/api/admin/company")).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/admin/company").header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content(COMPANY)).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/product-groups")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/admin/product-photos").header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content(PHOTO)).andExpect(status().isUnauthorized());
		mvc.perform(delete("/api/admin/product-groups/1").header("X-Requested-With", "XMLHttpRequest"))
				.andExpect(status().isUnauthorized());
		// A forged cross-site request lacks the script header, even with valid credentials.
		mvc.perform(put("/api/admin/company").with(httpBasic("admin", "test-pass"))
				.contentType(MediaType.APPLICATION_JSON).content(COMPANY)).andExpect(status().isForbidden());
		verifyNoInteractions(companyService, photoService);
	}

	// ---------- Company ----------

	@Test
	void saveCompany() throws Exception {
		given(companyService.update(any())).willReturn(new AdminCompany("Hansu Controls", "/logo.png", List.of("Plot W-281"),
				"Rabale MIDC", List.of("98215 50302"), List.of("hansucontrols@gmail.com"), null));

		mvc.perform(json(put("/api/admin/company"), COMPANY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Hansu Controls"))
				.andExpect(jsonPath("$.phones[0]").value("98215 50302"));
	}

	@Test
	void companyFieldErrorsNameTheLine() throws Exception {
		String bad = """
				{"name": " ", "logoUrl": "", "address": [], "shortAddress": "x",
				 "phones": ["98215 50302", "+91 98215 50302", "12345"], "emails": ["ok@example.com", "not-an-email"]}
				""";
		mvc.perform(json(put("/api/admin/company"), bad))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.logoUrl").exists())
				.andExpect(jsonPath("$.errors.address").value("enter at least one line"))
				.andExpect(jsonPath("$.errors['phones[0]']").doesNotExist())
				.andExpect(jsonPath("$.errors['phones[1]']").value(SiteDtos.PHONE_MESSAGE))
				.andExpect(jsonPath("$.errors['phones[2]']").value(SiteDtos.PHONE_MESSAGE))
				.andExpect(jsonPath("$.errors['emails[1]']").exists());

		String tooMany = COMPANY.replace("\"phones\": [\"98215 50302\", \"022-2769-1234\"]",
				"\"phones\": [\"9821550301\", \"9821550302\", \"9821550303\", \"9821550304\", \"9821550305\"]")
				.replace("Rabale MIDC, Navi Mumbai\"", "Rabale MIDC,\\nNavi Mumbai\"");
		mvc.perform(json(put("/api/admin/company"), tooMany))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.phones").value("can have at most 4 numbers"))
				.andExpect(jsonPath("$.errors.shortAddress").value("must be on one line"));
		verifyNoInteractions(companyService);
	}

	@Test
	void missingLogoUploadIs400OnLogoUrl() throws Exception {
		given(companyService.update(any(CompanyRequest.class)))
				.willThrow(new InvalidFieldException("logoUrl", "The uploaded logo wasn't found. Upload it again."));

		mvc.perform(json(put("/api/admin/company"), COMPANY))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.logoUrl").value("The uploaded logo wasn't found. Upload it again."));
	}

	// ---------- Tabs and photos ----------

	@Test
	void listTabs() throws Exception {
		given(photoService.list()).willReturn(List.of(new AdminGroup(1, "Flameproof", List.of(photo(10)), 30), new AdminGroup(2, "New", List.of(), 30)));

		mvc.perform(admin(get("/api/admin/product-groups")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.groups[0].name").value("Flameproof"))
				.andExpect(jsonPath("$.groups[0].photos[0].id").value(10))
				.andExpect(jsonPath("$.groups[0].maxPhotos").value(30))
				.andExpect(jsonPath("$.groups[1].photos").isEmpty())
				.andExpect(jsonPath("$.maxTabs").value(10));
	}

	@Test
	void theEleventhTabIsRefusedWith409() throws Exception {
		given(photoService.createGroup(any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT,
				"There are already 10 tabs, the most the home page can hold. Delete one first."));

		mvc.perform(json(post("/api/admin/product-groups"), "{\"name\": \"Eleventh\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("There are already 10 tabs, the most the home page can hold. Delete one first."));
	}

	@Test
	void createTabAndPhotoReturn201() throws Exception {
		given(photoService.createGroup(any())).willReturn(new AdminGroup(4, "Explosion Proof", List.of(), 30));
		given(photoService.createPhoto(any())).willReturn(photo(40));

		mvc.perform(json(post("/api/admin/product-groups"), "{\"name\": \"Explosion Proof\"}"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/admin/product-groups/4"));
		mvc.perform(json(post("/api/admin/product-photos"), PHOTO))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/admin/product-photos/40"))
				.andExpect(jsonPath("$.groupId").value(1));
	}

	@Test
	void invalidTabAndPhotoBodies() throws Exception {
		mvc.perform(json(post("/api/admin/product-groups"), "{\"name\": \"" + "x".repeat(41) + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists());
		mvc.perform(json(post("/api/admin/product-photos"), "{\"name\": \" \", \"imageUrl\": \"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.groupId").exists())
				.andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.imageUrl").exists());
		verifyNoInteractions(photoService);
	}

	@Test
	void notFoundAndConflicts() throws Exception {
		given(photoService.renameGroup(eq(99L), any())).willReturn(Optional.empty());
		given(photoService.deleteGroup(99)).willReturn(false);
		given(photoService.deleteGroup(1)).willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "The tab \"Flameproof\" still has 7 products."));
		given(photoService.updatePhoto(eq(99L), any(PhotoRequest.class))).willReturn(Optional.empty());
		given(photoService.deletePhoto(99)).willReturn(false);
		given(photoService.deletePhoto(10)).willReturn(true);
		given(photoService.reorderPhotos(eq(99L), any())).willReturn(Optional.empty());

		mvc.perform(json(put("/api/admin/product-groups/99"), "{\"name\": \"X\"}")).andExpect(status().isNotFound());
		mvc.perform(admin(delete("/api/admin/product-groups/99"))).andExpect(status().isNotFound());
		mvc.perform(admin(delete("/api/admin/product-groups/1")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("The tab \"Flameproof\" still has 7 products."));
		mvc.perform(json(put("/api/admin/product-photos/99"), PHOTO)).andExpect(status().isNotFound());
		mvc.perform(admin(delete("/api/admin/product-photos/99"))).andExpect(status().isNotFound());
		mvc.perform(admin(delete("/api/admin/product-photos/10"))).andExpect(status().isNoContent());
		mvc.perform(admin(get("/api/admin/product-photos/99"))).andExpect(status().isNotFound());
		mvc.perform(admin(get("/api/admin/product-groups/99"))).andExpect(status().isNotFound());
		mvc.perform(json(put("/api/admin/product-groups/99/order"), "{\"ids\": []}")).andExpect(status().isNotFound());
	}

	@Test
	void reorderEndpoints() throws Exception {
		given(photoService.reorderGroups(List.of(3L, 1L))).willReturn(List.of());
		given(photoService.reorderPhotos(1L, List.of(11L, 10L))).willReturn(Optional.of(List.of(photo(11), photo(10))));

		mvc.perform(json(put("/api/admin/product-groups/order"), "{\"ids\": [3, 1]}")).andExpect(status().isOk());
		mvc.perform(json(put("/api/admin/product-groups/1/order"), "{\"ids\": [11, 10]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(11));
		mvc.perform(json(put("/api/admin/product-groups/order"), "{}")).andExpect(status().isBadRequest());
	}
}
