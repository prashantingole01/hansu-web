package com.hansucontrols.service.files;

import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.files.FileService.Download;
import com.hansucontrols.service.files.FileService.StoredFile;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

@RestController
public class FileController {

	private final FileService files;

	public FileController(FileService files) {
		this.files = files;
	}

	/**
	 * Admin upload. Form fields: file (the file), kind ("catalogue", "logo", "product_photo", or the parked
	 * "datasheet" and "drawing"). Returns the URL to put in a catalogue's fileUrl, the company's logoUrl or a
	 * product photo's imageUrl (or a parked product's datasheetUrl / drawingUrl).
	 */
	@PostMapping(path = "/api/admin/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<StoredFile> upload(@RequestParam MultipartFile file, @RequestParam String kind) throws IOException {
		FileKind fileKind;
		try {
			fileKind = FileKind.valueOf(kind.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "kind must be one of: " + Arrays.stream(FileKind.values())
					.map(k -> k.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
		}
		StoredFile stored = files.store(fileKind, file);
		AdminAudit.record("uploaded a " + fileKind.label() + " file " + AdminAudit.quoted(file.getOriginalFilename()) + " ("
				+ Math.ceilDiv(stored.size(), 1024) + " KB) as " + stored.url());
		return ResponseEntity.status(HttpStatus.CREATED).body(stored);
	}

	/** Public download. Names are random and never reused, so responses can be cached for a long time. */
	@GetMapping("/api/files/{folder}/{name}")
	public ResponseEntity<Resource> download(@PathVariable String folder, @PathVariable String name) {
		Download d = files.find(folder, name)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found"));
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(d.type().mediaType()))
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(name).build().toString())
				.header("X-Content-Type-Options", "nosniff")
				.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
				.body(d.resource());
	}
}
