package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueItem;
import com.hansucontrols.service.catalogue.CatalogueService.CatalogueFile;
import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import com.hansucontrols.service.files.FileService.Download;
import com.hansucontrols.service.files.FileType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class CatalogueControllerTest {

	static final byte[] PDF = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CatalogueService service;

	static CatalogueFile file(String name) {
		return new CatalogueFile(name, "\"0a1b2c3d-0000-4000-8000-00000000abcd.pdf\"", new Download(new ByteArrayResource(PDF), FileType.PDF));
	}

	@Test
	void listIsPublic() throws Exception {
		given(service.listPublic()).willReturn(List.of(new CatalogueItem(3, "Flameproof Junction Box", "/api/catalogues/3/Flameproof-Junction-Box.pdf", 1234)));

		mvc.perform(get("/api/catalogues"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].title").value("Flameproof Junction Box"))
				.andExpect(jsonPath("$[0].fileUrl").value("/api/catalogues/3/Flameproof-Junction-Box.pdf"))
				.andExpect(jsonPath("$[0].sizeBytes").value(1234));
	}

	@Test
	void servesPdfInlineUnderItsTitle() throws Exception {
		given(service.file(3)).willReturn(Optional.of(file("Flameproof Junction Box, 100 mm Dia.pdf")));

		mvc.perform(get("/api/catalogues/3/any-name.pdf"))
				// No policy on the PDF itself: object-src 'none' can keep Chrome's viewer from showing it.
				.andExpect(header().doesNotExist("Content-Security-Policy"))
				.andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("Content-Disposition", "inline; filename=\"Flameproof Junction Box, 100 mm Dia.pdf\""))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("Cache-Control", "no-cache"))
				.andExpect(header().string("ETag", "\"0a1b2c3d-0000-4000-8000-00000000abcd.pdf\""))
				.andExpect(content().bytes(PDF));
	}

	@Test
	void headAnswersLikeGetWithoutSigningIn() throws Exception {
		// Link checkers and download managers ask with HEAD first: the same headers as GET, and no body.
		given(service.listPublic()).willReturn(List.of());
		given(service.file(3)).willReturn(Optional.of(file("Flameproof Junction Box.pdf")));
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head("/api/catalogues"))
				.andExpect(status().isOk());
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head("/api/catalogues/3/x.pdf"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("Content-Length", String.valueOf(PDF.length)))
				.andExpect(header().string("Content-Disposition", "inline; filename=\"Flameproof Junction Box.pdf\""));
		// Only the public addresses: HEAD on the admin API, or an unknown one, still needs the password.
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head("/api/admin/catalogues"))
				.andExpect(status().isUnauthorized());
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head("/api/nothing"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void nonAsciiTitlesAreEncoded() throws Exception {
		given(service.file(4)).willReturn(Optional.of(file("Junction Box – 100 mm.pdf")));

		mvc.perform(get("/api/catalogues/4/x.pdf"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("UTF-8''Junction%20Box%20%E2%80%93%20100%20mm.pdf")));
	}

	@Test
	void unchangedFileIs304() throws Exception {
		given(service.file(3)).willReturn(Optional.of(file("A.pdf")));

		mvc.perform(get("/api/catalogues/3/A.pdf").header("If-None-Match", "\"0a1b2c3d-0000-4000-8000-00000000abcd.pdf\""))
				.andExpect(status().isNotModified());
		mvc.perform(get("/api/catalogues/3/A.pdf").header("If-None-Match", "\"some-older-file.pdf\""))
				.andExpect(status().isOk());
	}

	@Test
	void unknownCatalogueIs404() throws Exception {
		given(service.file(99)).willReturn(Optional.empty());

		mvc.perform(get("/api/catalogues/99/x.pdf")).andExpect(status().isNotFound());
		mvc.perform(get("/api/catalogues/not-a-number/x.pdf")).andExpect(status().is4xxClientError());
	}
}
