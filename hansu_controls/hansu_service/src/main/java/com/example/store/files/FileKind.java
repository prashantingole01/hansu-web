package com.example.store.files;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/** What an upload is for; decides its folder and which file types are accepted. */
public enum FileKind {

	CATALOGUE("catalogues", Set.of(FileType.PDF)),
	DATASHEET("datasheets", Set.of(FileType.PDF)),
	DRAWING("drawings", Set.of(FileType.PDF, FileType.PNG, FileType.JPEG, FileType.WEBP));

	private final String folder;
	private final Set<FileType> allowed;

	FileKind(String folder, Set<FileType> allowed) {
		this.folder = folder;
		this.allowed = allowed;
	}

	public String folder() {
		return folder;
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
