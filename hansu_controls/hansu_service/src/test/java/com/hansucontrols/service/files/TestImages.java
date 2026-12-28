package com.hansucontrols.service.files;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Real image files for tests: product photos are decoded on upload, so a few header bytes no longer do. */
public final class TestImages {

	/** A 4×4 PNG: a valid product photo, small enough to be stored as uploaded. */
	public static final byte[] SMALL_PNG = png(gradient(4, 4));

	private TestImages() {
	}

	/** An opaque image with colours changing across it, like a photo (a flat colour would compress to nothing). */
	public static BufferedImage gradient(int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				image.setRGB(x, y, (x * 255 / width) << 16 | (y * 255 / height) << 8 | ((x + y) % 256));
			}
		}
		return image;
	}

	public static byte[] png(BufferedImage image) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(image, "png", out);
			return out.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static byte[] jpeg(BufferedImage image, float quality) {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality);
			writer.write(null, new IIOImage(image, null, null), param);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	public static BufferedImage read(byte[] bytes) {
		try {
			return ImageIO.read(new ByteArrayInputStream(bytes));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** The JPEG with an EXIF segment holding just the orientation tag, put after the JFIF segment as cameras do. */
	public static byte[] withOrientation(byte[] jpeg, int orientation, boolean littleEndian) {
		ByteBuffer tiff = ByteBuffer.allocate(26).order(littleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
		tiff.put(littleEndian ? (byte) 'I' : (byte) 'M').put(littleEndian ? (byte) 'I' : (byte) 'M').putShort((short) 42).putInt(8);
		tiff.putShort((short) 1);                                                   // one directory entry:
		tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1);                // orientation, a SHORT, one value
		tiff.putShort((short) orientation).putShort((short) 0);                     // the value, padded to 4 bytes
		tiff.putInt(0);                                                             // no next directory
		byte[] exif = ByteBuffer.allocate(6 + 26).put("Exif\0\0".getBytes()).put(tiff.array()).array();

		int insertAt = 2;
		if ((jpeg[2] & 0xFF) == 0xFF && (jpeg[3] & 0xFF) == 0xE0) { // after the JFIF APP0 segment
			insertAt = 4 + ((jpeg[4] & 0xFF) << 8 | (jpeg[5] & 0xFF));
		}
		int length = exif.length + 2;
		return ByteBuffer.allocate(jpeg.length + 2 + length)
				.put(jpeg, 0, insertAt)
				.put((byte) 0xFF).put((byte) 0xE1).put((byte) (length >> 8)).put((byte) length)
				.put(exif)
				.put(jpeg, insertAt, jpeg.length - insertAt)
				.array();
	}
}
