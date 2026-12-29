package com.hansucontrols.service.activity;

import com.hansucontrols.service.catalogue.AdminCatalogueController;
import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogue;
import com.hansucontrols.service.catalogue.CatalogueService;
import com.hansucontrols.service.config.SecurityConfig;
import com.hansucontrols.service.config.TestAdminUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * One row per admin change through the real web set-up: success and failure, with the reason the admin was told.
 * The service is a mock here, so the action and item come from the address, as for an action that fails early.
 */
@WebMvcTest(AdminCatalogueController.class)
@Import({SecurityConfig.class, TestAdminUser.class})
class ActivityWebTest {

	static final String FILE = "/api/files/catalogues/0a1b2c3d-0000-4000-8000-00000000abcd.pdf";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	CatalogueService service;

	@MockitoBean
	ActivityStore activity;

	MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request, String body) {
		return request.with(httpBasic("admin", "test-pass")).header("X-Requested-With", "XMLHttpRequest")
				.contentType(MediaType.APPLICATION_JSON).content(body).with(r -> {
					r.setRemoteAddr("203.0.113.5");
					return r;
				});
	}

	AdminActivity recorded() {
		ArgumentCaptor<AdminActivity> row = ArgumentCaptor.forClass(AdminActivity.class);
		verify(activity).record(row.capture());
		return row.getValue();
	}

	@Test
	void aSuccessfulChange() throws Exception {
		given(service.update(anyLong(), any())).willReturn(Optional.of(
				new AdminCatalogue(3, "Junction Boxes", FILE, "/api/catalogues/3/Junction-Boxes.pdf", 1234, LocalDateTime.now())));
		mvc.perform(admin(put("/api/admin/catalogues/3"), "{\"title\":\"Junction Boxes\",\"fileUrl\":\"" + FILE + "\"}"))
				.andExpect(status().isOk());

		AdminActivity row = recorded();
		assertThat(List.of(row.getAction(), row.getTarget(), row.getOutcome(), row.getUsername(), row.getAddress()))
				.containsExactly("CHANGE", "catalogue", "SUCCESS", "admin", "203.0.113.5");
		assertThat(row.getTargetId()).isEqualTo(3L);
		assertThat(row.getReason()).isNull();
	}

	@Test
	void aRefusedChangeSaysWhy() throws Exception {
		mvc.perform(admin(put("/api/admin/catalogues/3"), "{\"title\":\"Line one\\nLine two\",\"fileUrl\":\"" + FILE + "\"}"))
				.andExpect(status().isBadRequest());

		AdminActivity row = recorded();
		assertThat(List.of(row.getAction(), row.getTarget(), row.getOutcome())).containsExactly("CHANGE", "catalogue", "FAILURE");
		assertThat(row.getReason()).isEqualTo("title: must be on one line");
	}

	@Test
	void aFullListAndAMissingCatalogueAreFailuresToo() throws Exception {
		given(service.create(any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT,
				"There are already 30 catalogues, the most the list can hold. Delete one first."));
		mvc.perform(admin(post("/api/admin/catalogues"), "{\"title\":\"One more\",\"fileUrl\":\"" + FILE + "\"}"))
				.andExpect(status().isConflict());
		AdminActivity row = recorded();
		assertThat(List.of(row.getAction(), row.getOutcome())).containsExactly("ADD", "FAILURE");
		assertThat(row.getReason()).startsWith("There are already 30 catalogues");

		clearInvocations(activity);
		given(service.delete(9)).willReturn(false);
		mvc.perform(admin(delete("/api/admin/catalogues/9"), "")).andExpect(status().isNotFound());
		row = recorded();
		assertThat(List.of(row.getAction(), row.getOutcome())).containsExactly("DELETE", "FAILURE");
		assertThat(row.getTargetId()).isEqualTo(9L);
		assertThat(row.getReason()).isEqualTo("No catalogue with id 9");
	}

	@Test
	void lookingIsNotRecorded() throws Exception {
		given(service.list()).willReturn(List.of());
		mvc.perform(get("/api/admin/catalogues").with(httpBasic("admin", "test-pass"))).andExpect(status().isOk());
		verifyNoInteractions(activity);
	}
}
