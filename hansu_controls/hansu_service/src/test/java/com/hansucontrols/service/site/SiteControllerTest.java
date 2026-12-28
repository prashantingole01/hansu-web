package com.hansucontrols.service.site;

import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import com.hansucontrols.service.site.SiteDtos.Company;
import com.hansucontrols.service.site.SiteDtos.PublicGroup;
import com.hansucontrols.service.site.SiteDtos.PublicPhoto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SiteController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class SiteControllerTest {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CompanyService company;

	@MockitoBean
	ProductPhotoService photos;

	@Test
	void publicWithoutLoginAndNeverCachedStale() throws Exception {
		given(company.company()).willReturn(new Company("Hansu Controls", "/logo.png", List.of("Plot W-281", "Navi Mumbai"),
				"Rabale MIDC", List.of("98215 50302"), List.of("hansucontrols@gmail.com")));
		given(photos.publicGroups()).willReturn(List.of(
				new PublicGroup(1, "Flameproof", List.of(new PublicPhoto(10, "Flameproof Break Glass", "/products/flp-break-glass.webp")))));

		mvc.perform(get("/api/site"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-cache"))
				.andExpect(jsonPath("$.company.name").value("Hansu Controls"))
				.andExpect(jsonPath("$.company.address[1]").value("Navi Mumbai"))
				.andExpect(jsonPath("$.company.phones[0]").value("98215 50302"))
				.andExpect(jsonPath("$.productGroups[0].name").value("Flameproof"))
				.andExpect(jsonPath("$.productGroups[0].photos[0].imageUrl").value("/products/flp-break-glass.webp"));
	}

	@Test
	void linesConverterRoundTrips() {
		LinesConverter c = new LinesConverter();
		assertThat(c.convertToDatabaseColumn(List.of("Plot W-281", "Navi Mumbai"))).isEqualTo("Plot W-281\nNavi Mumbai");
		assertThat(c.convertToEntityAttribute("Plot W-281\r\nNavi Mumbai\n")).containsExactly("Plot W-281", "Navi Mumbai");
		assertThat(c.convertToEntityAttribute("")).isEmpty();
	}
}
