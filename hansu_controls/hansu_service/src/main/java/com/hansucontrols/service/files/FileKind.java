package com.hansucontrols.service.files;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** What an upload is for; decides its folder, which file types are accepted and how large it may be. */
public enum FileKind {

	CATALOGUE("catalogues", 20, Set.of(FileType.PDF)),
	DATASHEET("datasheets", 20, Set.of(FileType.PDF)),
	DRAWING("drawings", 20, Set.of(FileType.PDF, FileType.PNG, FileType.JPEG, FileType.WEBP)),
	/** The company logo in the site header and footer: on every page, so kept small. */
	LOGO("logos", 2, Set.of(FileType.PNG, FileType.JPEG, FileType.WEBP)),
	/** A product photo on the home page: stored at most 800 px on its longest side (see ImageShrinker). */
	PRODUCT_PHOTO("photos", 5, Set.of(FileType.PNG, FileType.JPEG, FileType.WEBP), 800);

	private static final long MB = 1024 * 1024;

	private final String folder;
	private final long maxBytes;
	private final Set<FileType> allowed;
	private final int maxImageSide;

	/** folder: lowercase letters only, as FileService's URL pattern expects. maxMegabytes: at most the multipart limit. */
	FileKind(String folder, int maxMegabytes, Set<FileType> allowed) {
		this(folder, maxMegabytes, allowed, 0);
	}

	/** maxImageSide: images are made smaller to fit this many pixels on their longest side; 0 stores files as uploaded. */
	FileKind(String folder, int maxMegabytes, Set<FileType> allowed, int maxImageSide) {
		this.folder = folder;
		this.maxBytes = maxMegabytes * MB;
		this.allowed = allowed;
		this.maxImageSide = maxImageSide;
	}

	public String folder() {
		return folder;
	}

	public long maxBytes() {
		return maxBytes;
	}

	/** The most pixels on an image's longest side once stored; 0 when files are stored as uploaded. */
	public int maxImageSide() {
		return maxImageSide;
	}

	/** For messages: "catalogue", "product photo". */
	public String label() {
		return name().toLowerCase(Locale.ROOT).replace('_', ' ');
	}

	public boolean accepts(FileType type) {
		return allowed.contains(type);
	}

	public Set<FileType> allowed() {
		return allowed;
	}

	public static Optional<FileKind> fromFolder(String folder) {
		return Arrays.stream(values()).filter(k -> k.folder.equals(folder)).findFirst();
	}
}
