package com.hansucontrols.service.files;

/**
 * Reads the EXIF orientation of a JPEG: how the camera was held. Phones save photos as the sensor saw them and
 * record the turn needed in this tag (1 = upright, 6 = needs a quarter turn clockwise, ...). Only the tag is read,
 * from the APP1 "Exif" segment's first directory; anything missing or malformed counts as upright.
 */
final class ExifOrientation {

	private static final int TAG_ORIENTATION = 0x0112;

	private ExifOrientation() {
	}

	/** 1 to 8, as EXIF defines them; 1 when there's no readable tag. */
	static int read(byte[] jpeg) {
		if (jpeg.length < 4 || u8(jpeg, 0) != 0xFF || u8(jpeg, 1) != 0xD8) {
			return 1;
		}
		int i = 2;
		while (i + 4 <= jpeg.length) {
			if (u8(jpeg, i) != 0xFF) {
				return 1;
			}
			int marker = u8(jpeg, i + 1);
			if (marker == 0xFF) { // fill byte before a marker
				i++;
				continue;
			}
			if (marker == 0xDA || marker == 0xD9) { // image data or end: the metadata segments come before them
				return 1;
			}
			int length = u16(jpeg, i + 2, false);
			int start = i + 4;
			int end = i + 2 + length;
			if (length < 2 || end > jpeg.length) {
				return 1;
			}
			if (marker == 0xE1 && length >= 8 && isExifHeader(jpeg, start)) {
				return fromTiff(jpeg, start + 6, end);
			}
			i = end;
		}
		return 1;
	}

	private static boolean isExifHeader(byte[] b, int at) {
		return b[at] == 'E' && b[at + 1] == 'x' && b[at + 2] == 'i' && b[at + 3] == 'f' && b[at + 4] == 0 && b[at + 5] == 0;
	}

	/** The TIFF structure inside the segment: byte order, then the first directory of 12-byte entries. */
	private static int fromTiff(byte[] b, int tiff, int end) {
		if (tiff + 8 > end) {
			return 1;
		}
		boolean littleEndian;
		if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
			littleEndian = true;
		} else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
			littleEndian = false;
		} else {
			return 1;
		}
		long directory = tiff + u32(b, tiff + 4, littleEndian);
		if (directory + 2 > end) {
			return 1;
		}
		int dir = (int) directory;
		int entries = u16(b, dir, littleEndian);
		for (int k = 0; k < entries; k++) {
			int entry = dir + 2 + 12 * k;
			if (entry + 12 > end) {
				return 1;
			}
			if (u16(b, entry, littleEndian) == TAG_ORIENTATION) {
				int value = u16(b, entry + 8, littleEndian);
				return value >= 1 && value <= 8 ? value : 1;
			}
		}
		return 1;
	}

	private static int u8(byte[] b, int at) {
		return b[at] & 0xFF;
	}

	private static int u16(byte[] b, int at, boolean littleEndian) {
		return littleEndian ? u8(b, at) | u8(b, at + 1) << 8 : u8(b, at) << 8 | u8(b, at + 1);
	}

	private static long u32(byte[] b, int at, boolean littleEndian) {
		return littleEndian
				? u8(b, at) | u8(b, at + 1) << 8 | u8(b, at + 2) << 16 | (long) u8(b, at + 3) << 24
				: (long) u8(b, at) << 24 | u8(b, at + 1) << 16 | u8(b, at + 2) << 8 | u8(b, at + 3);
	}
}
