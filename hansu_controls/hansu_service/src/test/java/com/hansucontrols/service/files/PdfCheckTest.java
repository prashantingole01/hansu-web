package com.hansucontrols.service.files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class PdfCheckTest {

	static final String RISKY = "This PDF contains scripts or attached files, which a catalogue doesn't need. "
			+ "Save it again with \"Print to PDF\" and upload that.";
	static final String DAMAGED = "The PDF couldn't be read; it may be damaged. Save it again and upload that.";

	static void check(byte[] pdf) {
		PdfCheck.check(pdf, FileKind.CATALOGUE);
	}

	@Test
	void aCatalogueWithTextALinkAndOpenAtPageOnePasses() {
		assertThatCode(() -> check(TestPdfs.SIMPLE)).doesNotThrowAnyException();
	}

	@Test
	void aCatalogueThatOnlyRestrictsCopyingPasses() {
		byte[] restricted = TestPdfs.restricted();
		org.assertj.core.api.Assertions.assertThat(new String(restricted, StandardCharsets.ISO_8859_1)).as("really encrypted").contains("/Encrypt");
		assertThatCode(() -> check(restricted)).doesNotThrowAnyException();
	}

	@Test
	void aScriptThatRunsOnOpeningIsRefused(CapturedOutput log) {
		assertThatThrownBy(() -> check(TestPdfs.scriptOnOpen())).isInstanceOf(InvalidFileException.class).hasMessage(RISKY);
		org.assertj.core.api.Assertions.assertThat(log.getOut()).contains("Refused a catalogue PDF: it contains /JS");
	}

	@Test
	void aScriptHiddenWhereNoReaderLooksIsStillFound() {
		assertThatThrownBy(() -> check(TestPdfs.scriptInAnUnusedCorner())).hasMessage(RISKY);
	}

	@Test
	void aLinkThatStartsAProgramIsRefused() {
		assertThatThrownBy(() -> check(TestPdfs.launchesAProgram())).hasMessage(RISKY);
	}

	@Test
	void hiddenFilesAreRefused() {
		assertThatThrownBy(() -> check(TestPdfs.attachedFile())).hasMessage(RISKY);
		assertThatThrownBy(() -> check(TestPdfs.fileOnThePage())).hasMessage(RISKY);
	}

	@Test
	void aPdfThatNeedsAPasswordIsRefused() {
		assertThatThrownBy(() -> check(TestPdfs.needsPassword()))
				.hasMessage("This PDF needs a password to open. Save it again without a password and upload that.");
	}

	@Test
	void damagedPdfsAreRefused() {
		assertThatThrownBy(() -> check("%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII)))
				.hasMessage(DAMAGED);
		byte[] cut = java.util.Arrays.copyOf(TestPdfs.SIMPLE, TestPdfs.SIMPLE.length / 3);
		assertThatThrownBy(() -> check(cut)).hasMessage(DAMAGED);
		assertThatThrownBy(() -> check(TestPdfs.nestedTooDeeply())).hasMessage(DAMAGED);
	}

	@Test
	void theMessageNamesTheKindOfFile() {
		assertThatThrownBy(() -> PdfCheck.check(TestPdfs.scriptOnOpen(), FileKind.LOGO))
				.hasMessageContaining("which a logo doesn't need");
	}
}
