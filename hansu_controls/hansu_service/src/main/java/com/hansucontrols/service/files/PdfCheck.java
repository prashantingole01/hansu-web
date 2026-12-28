package com.hansucontrols.service.files;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObjectKey;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;

/**
 * Refuses PDFs with the parts malware uses (decided 2026-12-28): scripts, actions that start a program, files hidden
 * inside, XFA forms (which carry scripts of their own) and embedded Flash. Catalogues made in Word or CorelDRAW never
 * have them, so a genuine one always passes; this protects visitors if the admin account is ever taken over. Links
 * to websites and "open at page 1" settings are fine. A PDF that needs a password to open, or can't be read, is
 * refused too: it can't be checked, and visitors couldn't open it either.
 * <p>
 * Every object in the file is checked, not only those a reader reaches from the pages, so nothing can hide in an
 * unused corner. What is inside fonts and images isn't checked; that would take a virus scanner.
 */
final class PdfCheck {

	/** Dictionary keys that only scripts and hidden files use: /JS, /JavaScript, /EmbeddedFiles, /EF, /XFA. */
	private static final Set<COSName> RISKY_KEYS = Set.of(COSName.JS, COSName.JAVA_SCRIPT, COSName.EMBEDDED_FILES,
			COSName.EF, COSName.XFA);
	/** Action types (/S) that run a script or start a program. */
	private static final Set<COSName> RISKY_ACTIONS = Set.of(COSName.JAVA_SCRIPT, COSName.getPDFName("Launch"));
	/** Object types (/Type, /Subtype): a hidden file, a file attached to a page, embedded Flash. */
	private static final Set<COSName> RISKY_TYPES = Set.of(COSName.getPDFName("EmbeddedFile"),
			COSName.getPDFName("FileAttachment"), COSName.getPDFName("RichMedia"));
	/** Deeper nesting than any real PDF has; a file built to exhaust the check is refused as damaged. */
	private static final int MAX_DEPTH = 64;

	private static final Logger log = LoggerFactory.getLogger(PdfCheck.class);

	private PdfCheck() {
	}

	/** Throws {@link InvalidFileException}, with a message for the admin, unless the PDF is safe to publish. */
	static void check(byte[] pdf, FileKind kind) {
		Optional<String> found;
		try (PDDocument document = Loader.loadPDF(pdf)) {
			found = findRisk(document.getDocument());
		} catch (InvalidPasswordException e) {
			throw new InvalidFileException("This PDF needs a password to open. Save it again without a password and upload that.");
		} catch (IOException | RuntimeException e) {
			throw new InvalidFileException("The PDF couldn't be read; it may be damaged. Save it again and upload that.");
		}
		if (found.isPresent()) {
			log.warn("Refused a {} PDF: it contains {}.", kind.label(), found.get());
			throw new InvalidFileException("This PDF contains scripts or attached files, which a " + kind.label()
					+ " doesn't need. Save it again with \"Print to PDF\" and upload that.");
		}
	}

	/** What makes the document risky, for the log ("/JS", "/S /Launch"); empty if nothing does. */
	private static Optional<String> findRisk(COSDocument document) throws IOException {
		Optional<String> inTrailer = findRisk(document.getTrailer(), 0);
		if (inTrailer.isPresent()) {
			return inTrailer;
		}
		// A copy: reading an object can add others (those packed in an object stream) to the table.
		for (COSObjectKey key : new ArrayList<>(document.getXrefTable().keySet())) {
			Optional<String> found = findRisk(document.getObjectFromPool(key).getObject(), 0);
			if (found.isPresent()) {
				return found;
			}
		}
		return Optional.empty();
	}

	/**
	 * Looks through one object and the dictionaries and arrays written inside it. References to other objects aren't
	 * followed: each object is checked on its own, from the file's table of objects.
	 */
	private static Optional<String> findRisk(COSBase base, int depth) throws IOException {
		if (depth > MAX_DEPTH) {
			throw new IOException("Nested more than " + MAX_DEPTH + " levels deep");
		}
		if (base instanceof COSDictionary dictionary) { // streams too: their dictionary
			for (COSName key : dictionary.keySet()) {
				if (RISKY_KEYS.contains(key)) {
					return Optional.of("/" + key.getName());
				}
			}
			for (COSName key : new COSName[] {COSName.S, COSName.TYPE, COSName.SUBTYPE}) {
				if (dictionary.getDictionaryObject(key) instanceof COSName value
						&& (key == COSName.S ? RISKY_ACTIONS : RISKY_TYPES).contains(value)) {
					return Optional.of("/" + key.getName() + " /" + value.getName());
				}
			}
			for (COSBase value : dictionary.getValues()) {
				Optional<String> found = findRisk(value, depth + 1);
				if (found.isPresent()) {
					return found;
				}
			}
		} else if (base instanceof COSArray array) {
			for (COSBase item : array) {
				Optional<String> found = findRisk(item, depth + 1);
				if (found.isPresent()) {
					return found;
				}
			}
		}
		return Optional.empty();
	}
}
