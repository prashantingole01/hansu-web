package com.hansucontrols.service.site;

import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.files.LocalFileStorage;
import com.hansucontrols.service.files.TestImages;
import com.hansucontrols.service.site.SiteDtos.AdminCompany;
import com.hansucontrols.service.site.SiteDtos.CompanyRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/** Company details rules with the real file storage (in a temp folder) and a mocked database. */
@ExtendWith(OutputCaptureExtension.class)
class CompanyServiceTest {

	static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

	@TempDir
	Path uploads;

	CompanyDetailsRepository repo = mock(CompanyDetailsRepository.class);
	FileService files;
	CompanyService service;
	CompanyDetails company;

	@BeforeEach
	void setUp() throws Exception {
		files = new FileService(new LocalFileStorage("local", uploads.toString()));
		service = new CompanyService(repo, files);
		company = new CompanyDetails("Hansu Controls", "/logo.png", List.of("Plot W-281", "Navi Mumbai"), "Rabale MIDC",
				List.of("98215 50302"), List.of("hansucontrols@gmail.com"));
		given(repo.findById(CompanyDetails.ID)).willReturn(Optional.of(company));
		// Stand-in for the transaction, so after-commit file deletions can be triggered by hand.
		TransactionSynchronizationManager.initSynchronization();
	}

	@AfterEach
	void tearDown() {
		TransactionSynchronizationManager.clearSynchronization();
	}

	String uploadLogo() throws Exception {
		return files.store(FileKind.LOGO, new MockMultipartFile("file", "logo.png", "image/png", PNG)).url();
	}

	boolean exists(String url) {
		return files.findByUrl(FileKind.LOGO, url).isPresent();
	}

	static CompanyRequest request(String logoUrl) {
		return new CompanyRequest("  Hansu Controls Pvt Ltd ", logoUrl, List.of(" Plot W-281, TTC Industrial Area ", "Navi Mumbai 400701"),
				" Rabale MIDC, Navi Mumbai ", List.of(" 98215 50302", "022 2769 1234 "), List.of(" sales@hansucontrols.in "));
	}

	@Test
	void theLogSaysWhichDetailsChangedAndTheirNewValues(CapturedOutput log) {
		service.update(request("/logo.png"));
		TransactionSynchronizationUtils.triggerAfterCommit();
		TransactionSynchronizationManager.clearSynchronization();
		TransactionSynchronizationManager.initSynchronization();
		CompanyRequest r = request("/logo.png");
		service.update(new CompanyRequest(r.name(), r.logoUrl(), r.address(), r.shortAddress(), java.util.List.of("99999 00000"), r.emails()));
		TransactionSynchronizationUtils.triggerAfterCommit();

		assertThat(log.getOut()).contains("changed the company details: phone numbers now \"99999 00000\"");
	}

	@Test
	void savesTrimmedDetailsAndKeepsTheLogo() {
		AdminCompany saved = service.update(request("/logo.png"));

		assertThat(saved.name()).isEqualTo("Hansu Controls Pvt Ltd");
		assertThat(saved.address()).containsExactly("Plot W-281, TTC Industrial Area", "Navi Mumbai 400701");
		assertThat(saved.shortAddress()).isEqualTo("Rabale MIDC, Navi Mumbai");
		assertThat(saved.phones()).containsExactly("98215 50302", "022 2769 1234");
		assertThat(saved.emails()).containsExactly("sales@hansucontrols.in");
		assertThat(saved.logoUrl()).isEqualTo("/logo.png");
		assertThat(TransactionSynchronizationManager.getSynchronizations()).as("only the change-log line; no file deleted").hasSize(1);
	}

	@Test
	void inAnAdminRequestTheOldLogoIsKeptForTheActivityRow() throws Exception {
		String oldLogo = uploadLogo();
		company.setLogoUrl(oldLogo);
		String newLogo = uploadLogo();
		com.hansucontrols.service.activity.ActivityDrafts.start("PUT", "/api/admin/company");
		try {
			service.update(request(newLogo));
			TransactionSynchronizationUtils.triggerAfterCommit();

			assertThat(exists(oldLogo)).as("kept until its activity row expires").isTrue();
			assertThat(com.hansucontrols.service.activity.ActivityDrafts.keptFiles()).containsExactly(oldLogo);
			assertThat(com.hansucontrols.service.activity.ActivityDrafts.changes().get("logo"))
					.containsEntry("old", oldLogo).containsEntry("new", newLogo);
			assertThat(com.hansucontrols.service.activity.ActivityDrafts.target()).isEqualTo("company");
		} finally {
			com.hansucontrols.service.activity.ActivityDrafts.clear();
		}
	}

	@Test
	void newLogoReplacesTheOldUploadAfterCommit() throws Exception {
		String oldLogo = uploadLogo();
		company.setLogoUrl(oldLogo);
		String newLogo = uploadLogo();

		service.update(request(newLogo));

		assertThat(company.getLogoUrl()).isEqualTo(newLogo);
		assertThat(exists(oldLogo)).as("kept until the change is committed").isTrue();
		TransactionSynchronizationUtils.triggerAfterCommit();
		assertThat(exists(oldLogo)).isFalse();
		assertThat(exists(newLogo)).isTrue();
	}

	@Test
	void replacingTheSeededLogoLeavesTheSiteFileAlone() throws Exception {
		service.update(request(uploadLogo()));

		// /logo.png is the frontend's own file, not an upload: nothing to delete.
		assertThat(TransactionSynchronizationManager.getSynchronizations()).as("only the change-log line; no file deleted").hasSize(1);
	}

	@Test
	void refusesALogoThatIsNotAnUploadedLogo() throws Exception {
		String photo = files.store(FileKind.PRODUCT_PHOTO, new MockMultipartFile("file", "p.png", "image/png", TestImages.SMALL_PNG)).url();

		for (String bad : List.of("/api/files/logos/0a1b2c3d-0000-4000-8000-00000000abcd.png", photo, "https://example.com/logo.png", "/other.png")) {
			assertThatThrownBy(() -> service.update(request(bad)))
					.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("logoUrl"));
		}
		assertThat(company.getName()).isEqualTo("Hansu Controls");
	}
}
