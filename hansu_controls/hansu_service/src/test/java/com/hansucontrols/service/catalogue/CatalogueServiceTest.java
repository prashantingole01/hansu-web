package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.activity.ActivityDrafts;
import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogue;
import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueRequest;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.files.LocalFileStorage;
import com.hansucontrols.service.files.TestPdfs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

/** Service rules with the real file storage (in a temp folder) and a mocked database. */
@ExtendWith(OutputCaptureExtension.class)
class CatalogueServiceTest {

	static final byte[] PDF = TestPdfs.SIMPLE;

	@TempDir
	Path uploads;

	CatalogueRepository repo = mock(CatalogueRepository.class);
	FileService files;
	CatalogueService service;

	@BeforeEach
	void setUp() throws Exception {
		files = new FileService(new LocalFileStorage("local", uploads.toString()));
		service = new CatalogueService(repo, files);
		// Stand-in for the transaction, so after-commit file deletions can be triggered by hand.
		TransactionSynchronizationManager.initSynchronization();
	}

	@AfterEach
	void tearDown() {
		TransactionSynchronizationManager.clearSynchronization();
	}

	String upload(byte[] content) throws Exception {
		return files.store(FileKind.CATALOGUE, new MockMultipartFile("file", "c.pdf", "application/pdf", content)).url();
	}

	boolean exists(String url) {
		return files.findByUrl(FileKind.CATALOGUE, url).isPresent();
	}

	static Catalogue catalogue(long id, String fileUrl, int sortOrder) {
		Catalogue c = new Catalogue("Catalogue " + id, fileUrl, 10, sortOrder);
		ReflectionTestUtils.setField(c, "id", id);
		return c;
	}

	static void commit() {
		TransactionSynchronizationUtils.triggerAfterCommit();
	}

	@Test
	void createAddsAtTheEndWithTheFilesRealSize() throws Exception {
		String url = upload(PDF);
		given(repo.findMaxSortOrder()).willReturn(4);
		given(repo.saveAndFlush(any())).willAnswer(inv -> {
			Catalogue c = inv.getArgument(0);
			ReflectionTestUtils.setField(c, "id", 9L);
			return c;
		});

		AdminCatalogue created = service.create(new CatalogueRequest("  Flameproof Junction Box  ", url));

		ArgumentCaptor<Catalogue> saved = ArgumentCaptor.forClass(Catalogue.class);
		verify(repo).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getTitle()).isEqualTo("Flameproof Junction Box");
		assertThat(saved.getValue().getFileSize()).isEqualTo(PDF.length);
		assertThat(saved.getValue().getSortOrder()).isEqualTo(5);
		assertThat(created.publicUrl()).isEqualTo("/api/catalogues/9/Flameproof-Junction-Box.pdf");
	}

	@Test
	void createRefusesAMissingUpload() {
		String gone = "/api/files/catalogues/0a1b2c3d-0000-4000-8000-00000000abcd.pdf";

		assertThatThrownBy(() -> service.create(new CatalogueRequest("X", gone)))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("fileUrl"));
		verify(repo, never()).saveAndFlush(any());
	}

	@Test
	void aFullListTakesNoNewCataloguesButTheyCanStillBeEdited() throws Exception {
		String url = upload(PDF);
		given(repo.saveAndFlush(any())).willAnswer(inv -> {
			Catalogue c = inv.getArgument(0);
			ReflectionTestUtils.setField(c, "id", 9L);
			return c;
		});
		given(repo.count()).willReturn(29L);
		service.create(new CatalogueRequest("The 30th", url));

		given(repo.count()).willReturn(30L);
		assertThatThrownBy(() -> service.create(new CatalogueRequest("The 31st", url)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> {
					assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(e.getReason()).isEqualTo("There are already 30 catalogues, the most the list can hold. Delete one first.");
				});
		verify(repo, times(1)).saveAndFlush(any());

		Catalogue c = catalogue(1, url, 1);
		given(repo.findById(1L)).willReturn(Optional.of(c));
		assertThat(service.update(1, new CatalogueRequest("Renamed", url))).hasValueSatisfying(a -> assertThat(a.title()).isEqualTo("Renamed"));
	}

	@Test
	void theActivityRowGetsTheOldAndNewTitleAndPdf() throws Exception {
		String oldUrl = upload(PDF);
		String newUrl = upload(TestPdfs.catalogue("A longer replacement catalogue"));
		Catalogue c = catalogue(1, oldUrl, 1);
		given(repo.findById(1L)).willReturn(Optional.of(c));
		ActivityDrafts.start("PUT", "/api/admin/catalogues/1");
		try {
			service.update(1, new CatalogueRequest("New title", newUrl));

			assertThat(ActivityDrafts.action()).isEqualTo("CHANGE");
			assertThat(ActivityDrafts.targetName()).isEqualTo("New title");
			assertThat(ActivityDrafts.changes().get("title")).containsEntry("old", "Catalogue 1").containsEntry("new", "New title");
			assertThat(ActivityDrafts.changes().get("PDF").get("old")).startsWith(oldUrl + " (");
			assertThat(ActivityDrafts.changes().get("PDF").get("new")).startsWith(newUrl + " (").endsWith(" KB)");
			assertThat(ActivityDrafts.keptFiles()).as("PDFs aren't kept: deleted as before").isEmpty();
			commit();
			assertThat(exists(oldUrl)).isFalse();
		} finally {
			ActivityDrafts.clear();
		}
	}

	@Test
	void replacingTheFileDeletesTheOldOneAfterCommit() throws Exception {
		String oldUrl = upload(PDF);
		byte[] replacement = TestPdfs.catalogue("A longer replacement catalogue");
		String newUrl = upload(replacement);
		Catalogue c = catalogue(1, oldUrl, 1);
		given(repo.findById(1L)).willReturn(Optional.of(c));

		service.update(1, new CatalogueRequest("New title", newUrl));

		assertThat(c.getFileUrl()).isEqualTo(newUrl);
		assertThat(c.getFileSize()).isEqualTo(replacement.length);
		assertThat(c.getTitle()).isEqualTo("New title");
		assertThat(exists(oldUrl)).as("kept until the change is committed").isTrue();
		commit();
		assertThat(exists(oldUrl)).isFalse();
		assertThat(exists(newUrl)).isTrue();
	}

	@Test
	void keepingTheFileLeavesItAlone() throws Exception {
		String url = upload(PDF);
		Catalogue c = catalogue(1, url, 1);
		given(repo.findById(1L)).willReturn(Optional.of(c));

		service.update(1, new CatalogueRequest("Renamed", url));
		commit();

		assertThat(c.getTitle()).isEqualTo("Renamed");
		assertThat(exists(url)).isTrue();
		assertThat(TransactionSynchronizationManager.getSynchronizations()).as("only the change-log line; no file deleted").hasSize(1);
	}

	@Test
	void updateOfUnknownIdIsEmpty() {
		given(repo.findById(5L)).willReturn(Optional.empty());

		assertThat(service.update(5, new CatalogueRequest("X", "/api/files/catalogues/x.pdf"))).isEmpty();
	}

	@Test
	void deleteRemovesTheFileAfterCommit(CapturedOutput log) throws Exception {
		String url = upload(PDF);
		Catalogue c = catalogue(1, url, 1);
		given(repo.findById(1L)).willReturn(Optional.of(c));

		assertThat(service.delete(1)).isTrue();
		verify(repo).delete(c);
		assertThat(exists(url)).isTrue();
		assertThat(log.getOut()).doesNotContain("deleted catalogue 1");
		commit();
		assertThat(exists(url)).isFalse();
		assertThat(log.getOut()).contains("Admin change by unknown from unknown: deleted catalogue 1 \"" + c.getTitle() + "\"");
	}

	@Test
	void deleteKeepsAFileAnotherCatalogueUses() throws Exception {
		String url = upload(PDF);
		given(repo.findById(1L)).willReturn(Optional.of(catalogue(1, url, 1)));
		given(repo.existsByFileUrl(url)).willReturn(true);

		service.delete(1);
		commit();

		assertThat(exists(url)).isTrue();
	}
}
