package com.hansucontrols.service.files;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Makes uploaded photos lighter for the website: at most {@code maxSide} pixels on the longest side, saved as JPEG,
 * or as PNG when the photo has see-through parts (so its background isn't filled in). Phone photos are turned
 * upright from their EXIF orientation, and re-saving drops their metadata (camera details, GPS position).
 * A photo is never made heavier: when the upload is lighter than the re-saved file, it is kept as uploaded, as long
 * as it is at most twice {@code maxSide} (larger ones are always shrunk, so visitors' phones never decode huge images).
 * Reads JPEG (CMYK too), PNG and WebP; the TwelveMonkeys plugins add what Java's own ImageIO lacks.
 */
final class ImageShrinker {

	static final float JPEG_QUALITY = 0.85f;
	/** Larger images are refused: decoding them would take too long. A 5 MB photo is far below this. */
	static final long MAX_PIXELS = 100_000_000L;
	/** Images with more pixels are decoded at a lower resolution (every 2nd or 3rd pixel), to save memory. */
	static final long DECODE_PIXELS = 16_000_000L;

	static {
		// Finds the TwelveMonkeys readers also when the first image is read on a server thread, and keeps
		// ImageIO's working copies in memory rather than in temporary files.
		ImageIO.scanForPlugins();
		ImageIO.setUseCache(false);
	}

	/** The file to store; {@code bytes} is the original when it was kept as uploaded. */
	record Result(byte[] bytes, FileType type, int width, int height) {
	}

	private ImageShrinker() {
	}

	/** @throws InvalidFileException when the image can't be read or has too many pixels */
	static Result shrink(byte[] original, FileType type, int maxSide) {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				throw unreadable();
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if ((long) width * height > MAX_PIXELS) {
					throw new InvalidFileException("The photo is " + width + " × " + height
							+ " pixels, too large to process. Use one under " + MAX_PIXELS / 1_000_000 + " megapixels.");
				}
				ImageReadParam param = reader.getDefaultReadParam();
				int step = (int) Math.ceil(Math.sqrt((double) width * height / DECODE_PIXELS));
				if (step > 1) {
					param.setSourceSubsampling(step, step, 0, 0);
				}
				BufferedImage decoded = reader.read(0, param);

				double scale = Math.min(1.0, (double) maxSide / Math.max(width, height));
				int targetWidth = Math.max(1, (int) Math.round(width * scale));
				int targetHeight = Math.max(1, (int) Math.round(height * scale));
				boolean alpha = decoded.getColorModel().hasAlpha();
				BufferedImage image = resize(decoded, targetWidth, targetHeight, alpha);
				if (alpha && isOpaque(image)) {
					image = copy(image, image.getWidth(), image.getHeight(), false, new AffineTransform());
					alpha = false;
				}
				if (type == FileType.JPEG) {
					image = upright(image, ExifOrientation.read(original));
				}

				byte[] bytes = alpha ? writePng(image) : writeJpeg(image);
				if (original.length <= bytes.length && Math.max(width, height) <= 2 * maxSide) {
					return new Result(original, type, width, height);
				}
				return new Result(bytes, alpha ? FileType.PNG : FileType.JPEG, image.getWidth(), image.getHeight());
			} finally {
				reader.dispose();
			}
		} catch (InvalidFileException e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			// Damaged or unusual files make decoders throw all sorts of exceptions.
			throw unreadable();
		}
	}

	/** Halves the size while it can, then one last step to the exact size, each smoothed: sharp without jagged edges. */
	private static BufferedImage resize(BufferedImage src, int width, int height, boolean alpha) {
		BufferedImage current = src;
		int w = src.getWidth();
		int h = src.getHeight();
		while (w / 2 >= width && h / 2 >= height) {
			w /= 2;
			h /= 2;
			current = copy(current, w, h, alpha, null);
		}
		return copy(current, width, height, alpha, null);
	}

	/**
	 * Draws src into a new image of the given size, scaled to fit it or placed by {@code transform}. Without alpha
	 * the new image is RGB on white, as JPEG needs.
	 */
	private static BufferedImage copy(BufferedImage src, int width, int height, boolean alpha, AffineTransform transform) {
		BufferedImage out = new BufferedImage(width, height, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		try {
			if (!alpha) {
				g.setColor(Color.WHITE);
				g.fillRect(0, 0, width, height);
			}
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			if (transform == null) {
				g.drawImage(src, 0, 0, width, height, null);
			} else {
				g.drawImage(src, transform, null);
			}
		} finally {
			g.dispose();
		}
		return out;
	}

	private static boolean isOpaque(BufferedImage image) {
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if (image.getRGB(x, y) >>> 24 != 0xFF) {
					return false;
				}
			}
		}
		return true;
	}

	/** Turns the image as its EXIF orientation (1 to 8) says, so it no longer depends on the tag. */
	static BufferedImage upright(BufferedImage image, int orientation) {
		int w = image.getWidth();
		int h = image.getHeight();
		// AffineTransform(m00, m10, m01, m11, m02, m12): x' = m00 x + m01 y + m02, y' = m10 x + m11 y + m12
		AffineTransform t = switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);  // mirrored
			case 3 -> new AffineTransform(-1, 0, 0, -1, w, h); // upside down
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);  // mirrored upside down
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);   // mirrored, on its side
			case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);  // needs a quarter turn clockwise
			case 7 -> new AffineTransform(0, -1, -1, 0, h, w); // mirrored, on its other side
			case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);  // needs a quarter turn anticlockwise
			default -> null;
		};
		if (t == null) {
			return image;
		}
		boolean sideways = orientation >= 5;
		boolean alpha = image.getColorModel().hasAlpha();
		return copy(image, sideways ? h : w, sideways ? w : h, alpha, t);
	}

	private static byte[] writeJpeg(BufferedImage image) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(JPEG_QUALITY);
			param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT); // shows blurry first, then sharp, on slow phones
			writer.write(null, new IIOImage(image, null, null), param);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	private static byte[] writePng(BufferedImage image) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		if (!ImageIO.write(image, "png", bytes)) {
			throw new IOException("No PNG writer");
		}
		return bytes.toByteArray();
	}

	private static InvalidFileException unreadable() {
		return new InvalidFileException("The photo couldn't be read; it may be damaged. Save it again as JPEG or PNG and upload that.");
	}
}
