package com.hansucontrols.service.catalogue;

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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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
		if (catalogues.count() >= MAX_CATALOGUES) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"There are already " + MAX_CATALOGUES + " catalogues, the most the list can hold. Delete one first.");
		}
		Catalogue c = new Catalogue(req.title().trim(), req.fileUrl(), sizeOf(req.fileUrl()), catalogues.findMaxSortOrder() + 1);
		catalogues.saveAndFlush(c);
		AdminAudit.record("added catalogue " + c.getId() + " " + AdminAudit.quoted(c.getTitle()));
		return AdminCatalogue.from(c);
	}

	/** Changes the title and, if fileUrl is a new upload, the PDF. Empty when there is no such catalogue. */
	public Optional<AdminCatalogue> update(long id, CatalogueRequest req) {
		Optional<Catalogue> found = catalogues.findById(id);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		Catalogue c = found.get();
		String oldUrl = c.getFileUrl();
		String oldTitle = c.getTitle();
		if (!oldUrl.equals(req.fileUrl())) {
			c.setFile(req.fileUrl(), sizeOf(req.fileUrl()));
		}
		c.setTitle(req.title().trim());
		catalogues.flush();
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
		Optional<Catalogue> found = catalogues.findById(id);
		if (found.isEmpty()) {
			return false;
		}
		catalogues.delete(found.get());
		catalogues.flush();
		AdminAudit.record("deleted catalogue " + id + " " + AdminAudit.quoted(found.get().getTitle()));
		deleteFileAfterCommitIfUnused(found.get().getFileUrl());
		return true;
	}

	/**
	 * Puts the catalogues in the given order. ids must list every catalogue exactly once; if the list changed
	 * since the admin loaded it (someone added or deleted one), nothing is changed and the answer is 409.
	 */
	public List<AdminCatalogue> reorder(List<Long> ids) {
		List<Catalogue> all = catalogues.findAllByOrderBySortOrderAscIdAsc();
		Map<Long, Catalogue> byId = all.stream().collect(Collectors.toMap(Catalogue::getId, Function.identity()));
		Set<Long> given = new HashSet<>(ids);
		if (given.size() != ids.size() || !given.equals(byId.keySet())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"The catalogue list has changed since this page was loaded. Reload the page and try again.");
		}
		for (int i = 0; i < ids.size(); i++) {
			byId.get(ids.get(i)).setSortOrder(i + 1);
		}
		catalogues.flush();
		AdminAudit.record("reordered the catalogues (new order: " + ids.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ")");
		return ids.stream().map(byId::get).map(AdminCatalogue::from).toList();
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
