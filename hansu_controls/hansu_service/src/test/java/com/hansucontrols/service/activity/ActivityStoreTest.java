package com.hansucontrols.service.activity;

import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.site.CompanyDetails;
import com.hansucontrols.service.site.CompanyDetailsRepository;
import com.hansucontrols.service.site.ProductPhotoRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

/** Saving rows, and keeping the table small: a year of rows, and only the old files they still need. */
class ActivityStoreTest {

	static final String UNUSED = "/api/files/photos/00000000-0000-4000-8000-000000000001.jpg";
	static final String ON_A_PRODUCT = "/api/files/photos/00000000-0000-4000-8000-000000000002.jpg";
	static final String THE_LOGO = "/api/files/logos/00000000-0000-4000-8000-000000000003.png";
	static final String KEPT_BY_A_NEWER_ROW = "/api/files/photos/00000000-0000-4000-8000-000000000004.jpg";

	Clock clock = Clock.fixed(Instant.parse("2026-12-26T10:00:00Z"), ZoneId.of("Asia/Kolkata"));
	AdminActivityRepository rows = mock(AdminActivityRepository.class);
	CompanyDetailsRepository companies = mock(CompanyDetailsRepository.class);
	ProductPhotoRepository photos = mock(ProductPhotoRepository.class);
	FileService files = mock(FileService.class);
	ActivityStore store = new ActivityStore(rows, companies, photos, files, clock);

	static AdminActivity row(String keptFiles) {
		return new AdminActivity("hansuteam", "203.0.113.5", "CHANGE", "product", 4L, "Lamp", "SUCCESS", null, null, keptFiles);
	}

	@Test
	void savesTheRowWithTheTime() {
		AdminActivity row = row(null);
		store.record(row);
		verify(rows).save(row);
		assertThat(row.getHappenedAt()).as("India time").isEqualTo(LocalDateTime.of(2026, 12, 26, 15, 30));
		verify(rows).findTop100ByHappenedAtBeforeOrderByHappenedAtAsc(LocalDateTime.of(2025, 12, 26, 15, 30));
	}

	@Test
	void rowsOlderThanAYearGoWithTheOldFilesOnlyTheyKept() {
		AdminActivity expired = row(UNUSED + " " + ON_A_PRODUCT + " " + THE_LOGO + " " + KEPT_BY_A_NEWER_ROW);
		given(rows.findTop100ByHappenedAtBeforeOrderByHappenedAtAsc(any())).willReturn(List.of(expired));
		given(photos.existsByImageUrl(ON_A_PRODUCT)).willReturn(true);
		CompanyDetails company = mock(CompanyDetails.class);
		given(company.getLogoUrl()).willReturn(THE_LOGO);
		given(companies.findAll()).willReturn(List.of(company));
		given(rows.existsByKeptFilesContaining(KEPT_BY_A_NEWER_ROW)).willReturn(true);

		store.record(row(null));

		verify(rows).deleteAllInBatch(List.of(expired));
		verify(files).deleteAfterCommit(UNUSED);
		verify(files, never()).deleteAfterCommit(ON_A_PRODUCT);
		verify(files, never()).deleteAfterCommit(THE_LOGO);
		verify(files, never()).deleteAfterCommit(KEPT_BY_A_NEWER_ROW);
	}

	@Test
	void nothingExpiredNothingDeleted() {
		given(rows.findTop100ByHappenedAtBeforeOrderByHappenedAtAsc(any())).willReturn(List.of());
		store.record(row(null));
		verify(rows, never()).deleteAllInBatch(any());
		verifyNoInteractions(files);
	}
}
