package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.activity.Activity;
import com.hansucontrols.service.activity.Activity.Action;
import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogue;
import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueItem;
import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueRequest;
import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.files.FileService.Download;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class CatalogueService {

	/** The most catalogues the list can hold. Adding one more is refused; delete one first. */
	public static final int MAX_CATALOGUES = 30;

	private final CatalogueRepository catalogues;
	private final FileService files;

	public CatalogueService(CatalogueRepository catalogues, FileService files) {
		this.catalogues = catalogues;
		this.files = files;
	}

	/** A catalogue's PDF, ready to send: the name a saved copy should get, and a tag that changes when the file is replaced. */
	public record CatalogueFile(String fileName, String etag, Download download) {
	}

	@Transactional(readOnly = true)
	public List<CatalogueItem> listPublic() {
		return catalogues.findAllByOrderBySortOrderAscIdAsc().stream().map(CatalogueItem::from).toList();
	}

	@Transactional(readOnly = true)
	public Optional<CatalogueFile> file(long id) {
		return catalogues.findById(id).flatMap(c -> files.findByUrl(FileKind.CATALOGUE, c.getFileUrl())
				.map(d -> new CatalogueFile(CatalogueDtos.fileName(c.getTitle()), etag(c.getFileUrl()), d)));
	}

	@Transactional(readOnly = true)
	public List<AdminCatalogue> list() {
		return catalogues.findAllByOrderBySortOrderAscIdAsc().stream().map(AdminCatalogue::from).toList();
	}

	@Transactional(readOnly = true)
	public Optional<AdminCatalogue> get(long id) {
		return catalogues.findById(id).map(AdminCatalogue::from);
	}

	/** Adds the catalogue at the end of the list; 409 when the list already has {@link #MAX_CATALOGUES}. */
	public AdminCatalogue create(CatalogueRequest req) {
		Activity.describe(Action.ADD, "catalogue", null, req.title().trim());
		if (catalogues.count() >= MAX_CATALOGUES) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"There are already " + MAX_CATALOGUES + " catalogues, the most the list can hold. Delete one first.");
		}
		Catalogue c = new Catalogue(req.title().trim(), req.fileUrl(), sizeOf(req.fileUrl()), catalogues.findMaxSortOrder() + 1);
		catalogues.saveAndFlush(c);
		Activity.identify(c.getId());
		Activity.changed("title", null, c.getTitle());
		Activity.changed("PDF", null, pdf(c.getFileUrl(), c.getFileSize()));
		AdminAudit.record("added catalogue " + c.getId() + " " + AdminAudit.quoted(c.getTitle()));
		return AdminCatalogue.from(c);
	}

	/** Changes the title and, if fileUrl is a new upload, the PDF. Empty when there is no such catalogue. */
	public Optional<AdminCatalogue> update(long id, CatalogueRequest req) {
		Activity.describe(Action.CHANGE, "catalogue", id, req.title().trim());
		Optional<Catalogue> found = catalogues.findById(id);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		Catalogue c = found.get();
		String oldUrl = c.getFileUrl();
		long oldSize = c.getFileSize();
		String oldTitle = c.getTitle();
		if (!oldUrl.equals(req.fileUrl())) {
			c.setFile(req.fileUrl(), sizeOf(req.fileUrl()));
		}
		c.setTitle(req.title().trim());
		catalogues.flush();
		Activity.changed("title", oldTitle, c.getTitle());
		Activity.changed("PDF", pdf(oldUrl, oldSize), pdf(c.getFileUrl(), c.getFileSize()));
		String changes = (oldTitle.equals(c.getTitle()) ? "" : "title was " + AdminAudit.quoted(oldTitle))
				+ (oldUrl.equals(c.getFileUrl()) ? "" : (oldTitle.equals(c.getTitle()) ? "" : "; ") + "new PDF");
		AdminAudit.record("changed catalogue " + id + " " + AdminAudit.quoted(c.getTitle()) + " (" + (changes.isEmpty() ? "no changes" : changes) + ")");
		if (!oldUrl.equals(c.getFileUrl())) {
			deleteFileAfterCommitIfUnused(oldUrl);
		}
		return Optional.of(AdminCatalogue.from(c));
	}

	/** Removes the catalogue and its PDF. False when there is no such catalogue. */
	public boolean delete(long id) {
		Activity.describe(Action.DELETE, "catalogue", id, null);
		Optional<Catalogue> found = catalogues.findById(id);
		if (found.isEmpty()) {
			return false;
		}
		Activity.name(found.get().getTitle());
		catalogues.delete(found.get());
		catalogues.flush();
		Activity.changed("title", found.get().getTitle(), null);
		Activity.changed("PDF", pdf(found.get().getFileUrl(), found.get().getFileSize()), null);
		AdminAudit.record("deleted catalogue " + id + " " + AdminAudit.quoted(found.get().getTitle()));
		deleteFileAfterCommitIfUnused(found.get().getFileUrl());
		return true;
	}

	/** A PDF as the activity row shows it: its address and size. */
	private static String pdf(String url, long bytes) {
		return url + " (" + Math.ceilDiv(bytes, 1024) + " KB)";
	}

	private long sizeOf(String fileUrl) {
		Download d = files.findByUrl(FileKind.CATALOGUE, fileUrl)
				.orElseThrow(() -> new InvalidFieldException("fileUrl", "The uploaded PDF wasn't found. Upload it again."));
		try {
			return d.resource().contentLength();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Stored file names are random and never reused, so the name works as a strong ETag. */
	private static String etag(String fileUrl) {
		return "\"" + fileUrl.substring(fileUrl.lastIndexOf('/') + 1) + "\"";
	}

	/** Deletes the PDF once the change is committed, unless another catalogue still uses it. */
	private void deleteFileAfterCommitIfUnused(String url) {
		if (catalogues.existsByFileUrl(url)) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				files.deleteByUrl(url);
			}
		});
	}
}
