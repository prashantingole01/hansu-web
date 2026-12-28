package com.hansucontrols.service.files;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Accepts uploads, names them, and maps between public URLs and storage keys. */
@Service
public class FileService {

	/** Public URL prefix of stored files; the frontend and the DB store URLs like /api/files/catalogues/x.pdf. */
	public static final String URL_PREFIX = "/api/files/";

	private static final Pattern NAME = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.([a-z]+)");
	private static final Pattern MANAGED_URL = Pattern.compile(Pattern.quote(URL_PREFIX) + "([a-z]+)/(" + NAME.pattern() + ")");
	private static final Logger log = LoggerFactory.getLogger(FileService.class);

	private final FileStorage storage;

	public FileService(FileStorage storage) {
		this.storage = storage;
	}

	public record StoredFile(String url, String originalName, long size, String contentType) {
	}

	public record Download(Resource resource, FileType type) {
	}

	public StoredFile store(FileKind kind, MultipartFile file) throws IOException {
		if (file.isEmpty()) {
			throw new InvalidFileException("The file is empty");
		}
		if (file.getSize() > kind.maxBytes()) {
			throw new FileTooLargeException("The file is larger than " + kind.maxBytes() / (1024 * 1024) + " MB, the limit for a " + kind.label());
		}
		try (InputStream in = new BufferedInputStream(file.getInputStream())) {
			in.mark(FileType.HEADER_BYTES);
			byte[] header = in.readNBytes(FileType.HEADER_BYTES);
			in.reset();

			FileType type = FileType.detect(header)
					.filter(kind::accepts)
					.orElseThrow(() -> new InvalidFileException(
							"A " + kind.label() + " must be " + describe(kind)));

			if (kind.maxImageSide() > 0) {
				return storeShrunk(kind, file, in.readAllBytes(), type);
			}
			if (type == FileType.PDF) {
				byte[] pdf = in.readAllBytes();
				PdfCheck.check(pdf, kind); // no scripts or hidden files
				String key = kind.folder() + "/" + UUID.randomUUID() + "." + type.extension();
				storage.store(key, new ByteArrayInputStream(pdf));
				return new StoredFile(URL_PREFIX + key, file.getOriginalFilename(), pdf.length, type.mediaType());
			}
			String key = kind.folder() + "/" + UUID.randomUUID() + "." + type.extension();
			storage.store(key, in);
			return new StoredFile(URL_PREFIX + key, file.getOriginalFilename(), file.getSize(), type.mediaType());
		}
	}

	/** Stores an image made smaller by {@link ImageShrinker}; its type can change (a large opaque PNG becomes JPEG). */
	private StoredFile storeShrunk(FileKind kind, MultipartFile file, byte[] original, FileType type) throws IOException {
		ImageShrinker.Result shrunk = ImageShrinker.shrink(original, type, kind.maxImageSide());
		String key = kind.folder() + "/" + UUID.randomUUID() + "." + shrunk.type().extension();
		storage.store(key, new ByteArrayInputStream(shrunk.bytes()));
		if (shrunk.bytes() != original) {
			log.info("Stored {} {} as {}x{} {}: {} KB instead of {} KB", kind.label(), key, shrunk.width(), shrunk.height(),
					shrunk.type(), Math.ceilDiv(shrunk.bytes().length, 1024), Math.ceilDiv(original.length, 1024));
		}
		return new StoredFile(URL_PREFIX + key, file.getOriginalFilename(), shrunk.bytes().length, shrunk.type().mediaType());
	}

	/** Looks up a file by the folder and name in its URL; empty for anything that isn't a valid stored file. */
	public Optional<Download> find(String folder, String name) {
		Matcher m = NAME.matcher(name);
		if (FileKind.fromFolder(folder).isEmpty() || !m.matches()) {
			return Optional.empty();
		}
		return FileType.fromExtension(m.group(1))
				.flatMap(type -> storage.load(folder + "/" + name).map(r -> new Download(r, type)));
	}

	/** The stored file behind a URL returned by {@link #store}, if it is of this kind and still exists. */
	public Optional<Download> findByUrl(FileKind kind, String url) {
		Matcher m = url == null ? null : MANAGED_URL.matcher(url);
		if (m == null || !m.matches() || !m.group(1).equals(kind.folder())) {
			return Optional.empty();
		}
		return find(m.group(1), m.group(2)).filter(d -> kind.accepts(d.type()));
	}

	/** True if the URL points at a file stored by this service (rather than an external link). */
	public static boolean isManaged(String url) {
		return url != null && MANAGED_URL.matcher(url).matches();
	}

	/** Deletes a stored file by its URL; external links and missing files are ignored. */
	public void deleteByUrl(String url) {
		Matcher m = url == null ? null : MANAGED_URL.matcher(url);
		if (m == null || !m.matches() || FileKind.fromFolder(m.group(1)).isEmpty()) {
			return;
		}
		try {
			storage.delete(m.group(1) + "/" + m.group(2));
		} catch (IOException e) {
			log.warn("Could not delete {}: {}", url, e.getMessage());
		}
	}

	/**
	 * Deletes a stored file once the current transaction commits, so a rolled-back change never loses its file.
	 * Without a transaction it deletes right away. Anything that isn't a stored file (such as the site's own
	 * /logo.png) is left alone.
	 */
	public void deleteAfterCommit(String url) {
		if (!isManaged(url)) {
			return;
		}
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			deleteByUrl(url);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				deleteByUrl(url);
			}
		});
	}

	private static String describe(FileKind kind) {
		return kind.allowed().stream().map(t -> t.name()).sorted().collect(Collectors.joining(", "));
	}
}
