package com.hansucontrols.service.files;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Real PDF files for tests: uploaded PDFs are read and checked, so a few header bytes no longer do. */
public final class TestPdfs {

	/** A one-page catalogue: a valid upload. */
	public static final byte[] SIMPLE = catalogue("Flameproof Junction Box");

	private TestPdfs() {
	}

	/**
	 * A one-page catalogue as Word or CorelDRAW makes one: text, a link to a website, and "open at page 1, whole page"
	 * (an action too, but a harmless one).
	 */
	public static byte[] catalogue(String title) {
		return build(document -> {
			PDPage page = document.getPage(0);
			PDAnnotationLink link = new PDAnnotationLink();
			link.setRectangle(new PDRectangle(72, 690, 200, 20));
			PDActionURI uri = new PDActionURI();
			uri.setURI("https://www.example.com/");
			link.setAction(uri);
			page.getAnnotations().add(link);
			PDPageFitDestination firstPage = new PDPageFitDestination();
			firstPage.setPage(page);
			document.getDocumentCatalog().setOpenAction(firstPage);
		}, title);
	}

	/** A script that runs when the PDF is opened, the usual malware trick. */
	public static byte[] scriptOnOpen() {
		return build(document -> document.getDocumentCatalog().setOpenAction(new PDActionJavaScript("app.alert('hi')")));
	}

	/** A script in an object no reader would look at, written inline (not as an object of its own). */
	public static byte[] scriptInAnUnusedCorner() {
		return build(document -> {
			COSDictionary script = new COSDictionary();
			script.setItem(COSName.S, COSName.JAVA_SCRIPT);
			script.setItem(COSName.JS, new COSString("app.alert('hi')"));
			COSArray hiding = new COSArray(List.of(new COSDictionary(), script));
			document.getDocumentCatalog().getCOSObject().setItem(COSName.getPDFName("Unused"), hiding);
		});
	}

	/** A link on the page that starts a program instead of opening a website. */
	public static byte[] launchesAProgram() {
		return build(document -> {
			COSDictionary launch = new COSDictionary();
			launch.setItem(COSName.S, COSName.getPDFName("Launch"));
			launch.setItem(COSName.F, new COSString("cmd.exe"));
			PDAnnotationLink link = new PDAnnotationLink();
			link.setRectangle(new PDRectangle(72, 690, 200, 20));
			link.getCOSObject().setItem(COSName.A, launch);
			document.getPage(0).getAnnotations().add(link);
		});
	}

	/** A file hidden in the PDF's list of attachments. */
	public static byte[] attachedFile() {
		return build(document -> {
			PDComplexFileSpecification spec = fileSpec(document);
			PDEmbeddedFilesNameTreeNode tree = new PDEmbeddedFilesNameTreeNode();
			tree.setNames(Map.of("setup.exe", spec));
			PDDocumentNameDictionary names = new PDDocumentNameDictionary(document.getDocumentCatalog());
			names.setEmbeddedFiles(tree);
			document.getDocumentCatalog().setNames(names);
		});
	}

	/** A file attached to the page as a paperclip icon. */
	public static byte[] fileOnThePage() {
		return build(document -> {
			PDAnnotationFileAttachment clip = new PDAnnotationFileAttachment();
			clip.setRectangle(new PDRectangle(72, 690, 20, 20));
			clip.setFile(fileSpec(document));
			document.getPage(0).getAnnotations().add(clip);
		});
	}

	/** Arrays nested 100 deep, as a file built to exhaust the check might be. */
	public static byte[] nestedTooDeeply() {
		return build(document -> {
			COSArray outer = new COSArray();
			COSArray inner = outer;
			for (int i = 0; i < 100; i++) {
				COSArray next = new COSArray();
				inner.add(next);
				inner = next;
			}
			document.getDocumentCatalog().getCOSObject().setItem(COSName.getPDFName("Deep"), outer);
		});
	}

	/** Opens without a password but restricts copying and editing, as many catalogues do. */
	public static byte[] restricted() {
		return encrypted("owner-secret", "");
	}

	/** Needs a password to open at all. */
	public static byte[] needsPassword() {
		return encrypted("owner-secret", "open-secret");
	}

	private static byte[] encrypted(String ownerPassword, String userPassword) {
		try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(SIMPLE)) {
			AccessPermission permissions = new AccessPermission();
			permissions.setCanModify(false);
			permissions.setCanExtractContent(false);
			StandardProtectionPolicy policy = new StandardProtectionPolicy(ownerPassword, userPassword, permissions);
			policy.setEncryptionKeyLength(128);
			document.protect(policy);
			return save(document);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static PDComplexFileSpecification fileSpec(PDDocument document) {
		try {
			PDEmbeddedFile file = new PDEmbeddedFile(document, new ByteArrayInputStream("MZ".getBytes(StandardCharsets.US_ASCII)));
			PDComplexFileSpecification spec = new PDComplexFileSpecification();
			spec.setFile("setup.exe");
			spec.setEmbeddedFile(file);
			return spec;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private interface Change {
		void apply(PDDocument document) throws IOException;
	}

	private static byte[] build(Change change) {
		return build(change, "Catalogue");
	}

	private static byte[] build(Change change, String title) {
		try (PDDocument document = new PDDocument()) {
			PDPage page = new PDPage(PDRectangle.A4);
			document.addPage(page);
			try (PDPageContentStream text = new PDPageContentStream(document, page)) {
				text.beginText();
				text.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 24);
				text.newLineAtOffset(72, 720);
				text.showText(title);
				text.endText();
			}
			change.apply(document);
			return save(document);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static byte[] save(PDDocument document) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		document.save(out);
		return out.toByteArray();
	}
}
