package com.hansucontrols.service.catalogue;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/** Request and response shapes of the public and admin catalogue APIs. */
public final class CatalogueDtos {

	private CatalogueDtos() {
	}

	/** What POST /api/admin/files returns for kind=catalogue. */
	/** Like the company and tab fields: a title is one line (it also becomes the PDF's file name when downloaded). */
	static final String ONE_LINE = "[^\\r\\n]*";
	static final String CATALOGUE_FILE = "/api/files/catalogues/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf";

	/**
	 * One row of the public Catalogues page. fileUrl serves the PDF under the catalogue's title
	 * (e.g. /api/catalogues/3/Flameproof-Junction-Box.pdf), so a saved copy gets a readable name.
	 */
	public record CatalogueItem(long id, String title, String fileUrl, long sizeBytes) {

		static CatalogueItem from(Catalogue c) {
			return new CatalogueItem(c.getId(), c.getTitle(), publicFileUrl(c), c.getFileSize());
		}
	}

	/** Admin view. fileUrl is the upload's own URL, which the edit form sends back unchanged to keep the file. */
	public record AdminCatalogue(long id, String title, String fileUrl, String publicUrl, long sizeBytes, LocalDateTime createdAt) {

		static AdminCatalogue from(Catalogue c) {
			return new AdminCatalogue(c.getId(), c.getTitle(), c.getFileUrl(), publicFileUrl(c), c.getFileSize(), c.getCreatedAt());
		}
	}

	/** GET /api/admin/catalogues: every catalogue in page order, and the most the list can hold. */
	public record AdminCatalogueList(List<AdminCatalogue> catalogues, int maxCatalogues) {
	}

	/**
	 * Body of POST /api/admin/catalogues and PUT /api/admin/catalogues/{id}.
	 * Upload the PDF to POST /api/admin/files (kind=catalogue) first and send the URL it returns.
	 */
	public record CatalogueRequest(
			@NotBlank @Size(max = 200) @Pattern(regexp = ONE_LINE, message = "must be on one line") String title,
			@NotBlank @Pattern(regexp = CATALOGUE_FILE, message = "must be a PDF uploaded as a catalogue") String fileUrl) {
	}

	/** Body of PUT /api/admin/catalogues/order: the id of every catalogue, in the new page order. */
	public record OrderRequest(@NotNull List<@NotNull Long> ids) {
	}

	static String publicFileUrl(Catalogue c) {
		return "/api/catalogues/" + c.getId() + "/" + slug(c.getTitle()) + ".pdf";
	}

	/** "Flameproof Junction Box, 100 mm Dia" → "Flameproof-Junction-Box-100-mm-Dia". */
	static String slug(String title) {
		String s = title.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
		return s.isEmpty() ? "catalogue" : s;
	}

	/** Name a saved copy gets: the title with characters that file names can't hold replaced, plus ".pdf". */
	static String fileName(String title) {
		String s = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "-").trim();
		return (s.isEmpty() ? "catalogue" : s) + ".pdf";
	}
}
