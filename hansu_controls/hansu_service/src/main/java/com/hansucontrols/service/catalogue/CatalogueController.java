package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueItem;
import com.hansucontrols.service.catalogue.CatalogueService.CatalogueFile;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Public catalogue list and PDFs (no login, see SecurityConfig). */
@RestController
@RequestMapping("/api/catalogues")
public class CatalogueController {

	private final CatalogueService service;

	public CatalogueController(CatalogueService service) {
		this.service = service;
	}

	/** Every catalogue in page order. */
	@GetMapping
	public List<CatalogueItem> list() {
		return service.listPublic();
	}

	/**
	 * The PDF, shown in the browser. The last part of the path is only there so the browser tab and a saved copy
	 * get a readable name; any name works. The URL stays the same when the admin replaces the file, so browsers
	 * must check back (no-cache); the ETag lets them skip the download when nothing changed.
	 */
	@GetMapping("/{id}/{name}")
	public ResponseEntity<Resource> file(@PathVariable long id, @PathVariable String name) {
		CatalogueFile f = service.file(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalogue not found"));
		ContentDisposition disposition = StandardCharsets.US_ASCII.newEncoder().canEncode(f.fileName())
				? ContentDisposition.inline().filename(f.fileName()).build()
				: ContentDisposition.inline().filename(f.fileName(), StandardCharsets.UTF_8).build();
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_PDF)
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.header("X-Content-Type-Options", "nosniff")
				.cacheControl(CacheControl.noCache())
				.eTag(f.etag())
				.body(f.download().resource());
	}
}
