package com.hansucontrols.service.files;

import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FileController.class)
@Import({SecurityConfig.class, TestAdminUser.class, FileService.class, LocalFileStorage.class})
class FileControllerTest {

	static final byte[] PDF = TestPdfs.SIMPLE;
	static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

	@TempDir
	static Path uploads;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry r) {
		r.add("app.storage.local-dir", uploads::toString);
	}

	@Autowired
	MockMvc mvc;

	MockMultipartHttpServletRequestBuilder upload(String kind, String name, byte[] content) {
		var req = multipart("/api/admin/files").file(new MockMultipartFile("file", name, "application/octet-stream", content));
		req.param("kind", kind);
		req.with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest");
		return req;
	}

	@Test
	void uploadsPdfAndServesItBack() throws Exception {
		String body = mvc.perform(upload("catalogue", "spec.pdf", PDF))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.matchesPattern("/api/files/catalogues/[0-9a-f-]{36}\\.pdf")))
				.andExpect(jsonPath("$.originalName").value("spec.pdf"))
				.andExpect(jsonPath("$.contentType").value("application/pdf"))
				.andReturn().getResponse().getContentAsString();
		String url = body.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1");

		// Public, no login
		mvc.perform(get(url))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
				.andExpect(header().doesNotExist("Content-Security-Policy"))
				.andExpect(content().bytes(PDF));
		// HEAD too (link checkers, download managers): the same headers, no password.
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head(url))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("Content-Length", String.valueOf(PDF.length)));
	}

	@Test
	void cataloguesArePdfOnly() throws Exception {
		mvc.perform(upload("catalogue", "Flameproof catalogue.pdf", PDF))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.matchesPattern("/api/files/catalogues/[0-9a-f-]{36}\\.pdf")))
				.andExpect(jsonPath("$.size").value(PDF.length));
		mvc.perform(upload("catalogue", "photo.pdf", PNG))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.errors.file").value("A catalogue must be PDF"));
	}

	@Test
	void typeComesFromContentNotName() throws Exception {
		// A PNG renamed to .pdf is still a PNG: allowed as a product photo, stored as .png
		mvc.perform(upload("product_photo", "fake.pdf", TestImages.SMALL_PNG))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.endsWith(".png")));
		// ...but not as a catalogue
		mvc.perform(upload("catalogue", "fake.pdf", PNG))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.errors.file").value("A catalogue must be PDF"));
	}

	@Test
	void rejectsUnknownTypesAndKinds() throws Exception {
		byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
		mvc.perform(upload("product_photo", "x.svg", svg)).andExpect(status().isUnsupportedMediaType());
		mvc.perform(upload("catalogue", "empty.pdf", new byte[0])).andExpect(status().isUnsupportedMediaType());
		mvc.perform(upload("photo", "x.pdf", PDF)).andExpect(status().isBadRequest());
	}

	@Test
	void logosAndProductPhotosAreImagesWithTheirOwnSizeLimits() throws Exception {
		mvc.perform(upload("logo", "logo.png", PNG))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.matchesPattern("/api/files/logos/[0-9a-f-]{36}\\.png")));
		mvc.perform(upload("product_photo", "photo.png", TestImages.SMALL_PNG))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.matchesPattern("/api/files/photos/[0-9a-f-]{36}\\.png")));
		mvc.perform(upload("product_photo", "photo.pdf", PDF))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.errors.file").value("A product photo must be JPEG, PNG, WEBP"));

		byte[] big = new byte[2 * 1024 * 1024 + 1];
		System.arraycopy(PNG, 0, big, 0, PNG.length);
		mvc.perform(upload("logo", "big.png", big))
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.errors.file").value("The file is larger than 2 MB, the limit for a logo"));
		// A real photo with padding after its end: over the logo's limit, within the product photo's.
		mvc.perform(upload("product_photo", "big.png", Arrays.copyOf(TestImages.SMALL_PNG, big.length))).andExpect(status().isCreated());
	}

	@Test
	void productPhotosAreShrunkButLogosAreStoredAsUploaded() throws Exception {
		byte[] photo = TestImages.jpeg(TestImages.gradient(2000, 1500), 0.95f);
		String body = mvc.perform(upload("product_photo", "camera.jpg", photo))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.endsWith(".jpg")))
				.andExpect(jsonPath("$.contentType").value("image/jpeg"))
				.andExpect(jsonPath("$.originalName").value("camera.jpg"))
				.andReturn().getResponse().getContentAsString();
		String url = body.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1");
		long size = Long.parseLong(body.replaceAll(".*\"size\":(\\d+).*", "$1"));

		byte[] stored = mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		BufferedImage image = TestImages.read(stored);
		assertThat(image.getWidth() + "x" + image.getHeight()).isEqualTo("800x600");
		assertThat(size).isEqualTo(stored.length).isLessThan(photo.length);

		byte[] logo = TestImages.png(TestImages.gradient(1600, 400));
		body = mvc.perform(upload("logo", "logo.png", logo)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		mvc.perform(get(body.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1"))).andExpect(content().bytes(logo));
	}

	@Test
	void aDamagedPhotoIsRefused() throws Exception {
		mvc.perform(upload("product_photo", "broken.png", PNG))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.errors.file").value("The photo couldn't be read; it may be damaged. Save it again as JPEG or PNG and upload that."));
	}

	@Test
	void uploadRequiresAdminAndScriptHeader() throws Exception {
		var file = new MockMultipartFile("file", "x.pdf", "application/pdf", PDF);
		mvc.perform(multipart("/api/admin/files").file(file).param("kind", "catalogue").header("X-Requested-With", "XMLHttpRequest"))
				.andExpect(status().isUnauthorized());
		// A cross-site form can send multipart, but not the header
		mvc.perform(multipart("/api/admin/files").file(file).param("kind", "catalogue").with(httpBasic("admin", "test-pass")))
				.andExpect(status().isForbidden());
	}

	@Test
	void downloadRejectsBadPaths() throws Exception {
		mvc.perform(get("/api/files/catalogues/not-a-uuid.pdf")).andExpect(status().isNotFound());
		mvc.perform(get("/api/files/secrets/00000000-0000-0000-0000-000000000000.pdf")).andExpect(status().isNotFound());
		mvc.perform(get("/api/files/catalogues/00000000-0000-0000-0000-000000000000.pdf")).andExpect(status().isNotFound());
		mvc.perform(get("/api/files/catalogues/..%2F..%2Fetc%2Fpasswd")).andExpect(status().is4xxClientError());
	}

	@Test
	void anUploadThatCantBeReadIs400Not500() throws Exception {
		// As Tomcat does for a request with no multipart boundary: reading its parts fails before any controller runs.
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/admin/files")
						.header("X-Requested-With", "XMLHttpRequest")
						.with(FileControllerTest::partsCantBeRead)
						.with(httpBasic("admin", "test-pass")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.file").value("The upload couldn't be read. Choose the file again and upload it."));
	}

	static org.springframework.mock.web.MockHttpServletRequest partsCantBeRead(org.springframework.mock.web.MockHttpServletRequest r) {
		var broken = new org.springframework.mock.web.MockHttpServletRequest(r.getServletContext(), r.getMethod(), r.getRequestURI()) {
			@Override
			public java.util.Collection<jakarta.servlet.http.Part> getParts() throws jakarta.servlet.ServletException {
				throw new jakarta.servlet.ServletException("the request was rejected because no multipart boundary was found");
			}
		};
		broken.setContextPath(r.getContextPath());
		broken.setServletPath(r.getServletPath());
		broken.setPathInfo(r.getPathInfo());
		broken.setRemoteAddr(r.getRemoteAddr());
		broken.setContentType("multipart/form-data");
		for (String name : java.util.Collections.list(r.getHeaderNames())) {
			if (!name.equalsIgnoreCase("Content-Type")) {
				broken.addHeader(name, r.getHeader(name));
			}
		}
		return broken;
	}

	@Test
	void failedTypeCheckLeavesNothingBehind() throws Exception {
		long before;
		try (var s = Files.walk(uploads)) { before = s.filter(Files::isRegularFile).count(); }
		mvc.perform(upload("catalogue", "x.txt", "hello".getBytes(StandardCharsets.UTF_8)))
				.andExpect(status().isUnsupportedMediaType());
		try (var s = Files.walk(uploads)) { assertThat(s.filter(Files::isRegularFile).count()).isEqualTo(before); }
	}

	@Test
	void aCataloguePdfWithAScriptIsRefusedAndNotStored() throws Exception {
		long before;
		try (var s = Files.walk(uploads)) { before = s.filter(Files::isRegularFile).count(); }
		mvc.perform(upload("catalogue", "Catalogue 2027.pdf", TestPdfs.scriptOnOpen()))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.errors.file").value("This PDF contains scripts or attached files, which a catalogue "
						+ "doesn't need. Save it again with \"Print to PDF\" and upload that."));
		try (var s = Files.walk(uploads)) { assertThat(s.filter(Files::isRegularFile).count()).isEqualTo(before); }
	}
}
