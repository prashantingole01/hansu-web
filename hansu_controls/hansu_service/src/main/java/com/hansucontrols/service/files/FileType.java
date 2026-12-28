package com.hansucontrols.service.files;

import java.util.Arrays;
import java.util.Optional;

/**
 * File types the store accepts, recognised from the file's first bytes (not its name or the
 * browser-supplied content type). SVG is deliberately absent: it can carry scripts.
 */
public enum FileType {

	PDF("pdf", "application/pdf"),
	PNG("png", "image/png"),
	JPEG("jpg", "image/jpeg"),
	WEBP("webp", "image/webp");

	/** Bytes needed by {@link #detect}. */
	public static final int HEADER_BYTES = 12;

	private final String extension;
	private final String mediaType;

	FileType(String extension, String mediaType) {
		this.extension = extension;
		this.mediaType = mediaType;
	}

	public String extension() {
		return extension;
	}

	public String mediaType() {
		return mediaType;
	}

	public static Optional<FileType> fromExtension(String ext) {
		return Arrays.stream(values()).filter(t -> t.extension.equals(ext)).findFirst();
	}

	/** Recognises a file from its first bytes. */
	public static Optional<FileType> detect(byte[] h) {
		if (startsWith(h, 0, '%', 'P', 'D', 'F', '-')) return Optional.of(PDF);
		if (startsWith(h, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return Optional.of(PNG);
		if (startsWith(h, 0, 0xFF, 0xD8, 0xFF)) return Optional.of(JPEG);
		if (startsWith(h, 0, 'R', 'I', 'F', 'F') && startsWith(h, 8, 'W', 'E', 'B', 'P')) return Optional.of(WEBP);
		return Optional.empty();
	}

	private static boolean startsWith(byte[] h, int offset, int... expected) {
		if (h.length < offset + expected.length) return false;
		for (int i = 0; i < expected.length; i++) {
			if ((h[offset + i] & 0xFF) != expected[i]) return false;
		}
		return true;
	}
}
