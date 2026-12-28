package com.hansucontrols.service.files;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;

import static com.hansucontrols.service.files.TestImages.gradient;
import static com.hansucontrols.service.files.TestImages.jpeg;
import static com.hansucontrols.service.files.TestImages.png;
import static com.hansucontrols.service.files.TestImages.read;
import static com.hansucontrols.service.files.TestImages.withOrientation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageShrinkerTest {

	static final int RED = 0xFF0000;

	// ---------- Size and format ----------

	@Test
	void aLargePhotoIsShrunkTo800PixelsOnItsLongestSide() {
		byte[] original = jpeg(gradient(2400, 1200), 0.95f);

		ImageShrinker.Result r = ImageShrinker.shrink(original, FileType.JPEG, 800);

		assertThat(r.type()).isEqualTo(FileType.JPEG);
		assertThat(size(r.bytes())).isEqualTo("800x400");
		assertThat(r.bytes().length).isLessThan(original.length);
	}

	@Test
	void anUprightPhotoIsMeasuredByItsHeight() {
		ImageShrinker.Result r = ImageShrinker.shrink(jpeg(gradient(1000, 3000), 0.9f), FileType.JPEG, 800);
		assertThat(size(r.bytes())).isEqualTo("267x800");
	}

	@Test
	void anOpaquePngBecomesJpeg() {
		ImageShrinker.Result r = ImageShrinker.shrink(png(gradient(1600, 1200)), FileType.PNG, 800);

		assertThat(r.type()).isEqualTo(FileType.JPEG);
		assertThat(size(r.bytes())).isEqualTo("800x600");
	}

	@Test
	void aPngWithSeeThroughPartsStaysPngAndKeepsThem() {
		BufferedImage image = new BufferedImage(1600, 1600, BufferedImage.TYPE_INT_ARGB);
		image.createGraphics().drawImage(gradient(1600, 1600), 0, 0, null);
		for (int y = 0; y < 400; y++) {
			for (int x = 0; x < 400; x++) {
				image.setRGB(x, y, 0); // fully transparent
			}
		}

		ImageShrinker.Result r = ImageShrinker.shrink(png(image), FileType.PNG, 800);

		assertThat(r.type()).isEqualTo(FileType.PNG);
		BufferedImage stored = read(r.bytes());
		assertThat(stored.getWidth()).isEqualTo(800);
		assertThat(stored.getRGB(20, 20) >>> 24).isZero();
		assertThat(stored.getRGB(600, 600) >>> 24).isEqualTo(0xFF);
	}

	@Test
	void aPngWithAnAlphaChannelButNothingSeeThroughBecomesJpeg() {
		BufferedImage image = new BufferedImage(1600, 1600, BufferedImage.TYPE_INT_ARGB);
		image.createGraphics().drawImage(gradient(1600, 1600), 0, 0, null);

		assertThat(ImageShrinker.shrink(png(image), FileType.PNG, 800).type()).isEqualTo(FileType.JPEG);
	}

	@Test
	void aSmallLightPhotoIsKeptAsUploaded() {
		byte[] original = jpeg(gradient(300, 200), 0.5f);

		ImageShrinker.Result r = ImageShrinker.shrink(original, FileType.JPEG, 800);

		assertThat(r.bytes()).isSameAs(original);
		assertThat(r.type()).isEqualTo(FileType.JPEG);
	}

	@Test
	void aPhotoIsNeverMadeHeavierUpToTwiceTheSize() throws IOException {
		// 1200×900 and 5 KB as WebP; shrunk it would be a 30 KB PNG (it has see-through parts).
		byte[] original = resource("see-through-1200x900.webp");

		ImageShrinker.Result r = ImageShrinker.shrink(original, FileType.WEBP, 800);

		assertThat(r.bytes()).isSameAs(original);
		assertThat(r.type()).isEqualTo(FileType.WEBP);
	}

	@Test
	void aSmallButHeavyPngIsResavedAsJpegAtTheSameSize() {
		BufferedImage noise = new BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB);
		Random random = new Random(1);
		for (int y = 0; y < 600; y++) {
			for (int x = 0; x < 600; x++) {
				noise.setRGB(x, y, random.nextInt(0x1000000));
			}
		}
		byte[] original = png(noise);

		ImageShrinker.Result r = ImageShrinker.shrink(original, FileType.PNG, 800);

		assertThat(r.type()).isEqualTo(FileType.JPEG);
		assertThat(size(r.bytes())).isEqualTo("600x600");
		assertThat(r.bytes().length).isLessThan(original.length);
	}

	// ---------- Other formats ----------

	@Test
	void readsWebpAndKeepsItsSeeThroughParts() throws IOException {
		// 2000×1500, transparent in its top-left 500×375 (made with Pillow; Java can't write WebP).
		ImageShrinker.Result r = ImageShrinker.shrink(resource("see-through-2000x1500.webp"), FileType.WEBP, 800);

		assertThat(r.type()).isEqualTo(FileType.PNG);
		BufferedImage stored = read(r.bytes());
		assertThat(stored.getWidth() + "x" + stored.getHeight()).isEqualTo("800x600");
		assertThat(stored.getRGB(20, 20) >>> 24).isZero();
		assertThat(stored.getRGB(600, 400) >>> 24).isEqualTo(0xFF);
	}

	@Test
	void readsCmykJpegsFromPrintFiles() throws IOException {
		// 1500×1000 CMYK, pure cyan in its top-left 375×250. Java's own JPEG reader refuses CMYK.
		ImageShrinker.Result r = ImageShrinker.shrink(resource("cmyk-1500x1000.jpg"), FileType.JPEG, 800);

		BufferedImage stored = read(r.bytes());
		assertThat(stored.getWidth() + "x" + stored.getHeight()).isEqualTo("800x533");
		int rgb = stored.getRGB(30, 30);
		assertThat(rgb >> 16 & 0xFF).as("red").isLessThan(100);
		assertThat(rgb >> 8 & 0xFF).as("green").isGreaterThan(130);
		assertThat(rgb & 0xFF).as("blue").isGreaterThan(180);
	}

	// ---------- Phone photos ----------

	@Test
	void aPhonePhotoIsTurnedUprightFromItsOrientationTag() {
		// Stored as the sensor saw it, landscape with a red block at the top left; the tag says "turn clockwise".
		BufferedImage sensor = gradient(1600, 800);
		for (int y = 0; y < 200; y++) {
			for (int x = 0; x < 400; x++) {
				sensor.setRGB(x, y, RED);
			}
		}
		byte[] original = withOrientation(jpeg(sensor, 0.9f), 6, false);

		ImageShrinker.Result r = ImageShrinker.shrink(original, FileType.JPEG, 800);

		BufferedImage stored = read(r.bytes());
		assertThat(stored.getWidth() + "x" + stored.getHeight()).isEqualTo("400x800");
		assertThat(isRed(stored.getRGB(390, 10))).as("top right is red").isTrue();
		assertThat(isRed(stored.getRGB(10, 10))).as("top left is not").isFalse();
	}

	@Test
	void everyOrientationIsTurnedTheRightWay() {
		// A 3×2 image with distinct corners; where the stored top-left and top-right pixels end up, per EXIF.
		BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
		int topLeft = 0x112233;
		int topRight = 0x445566;
		image.setRGB(0, 0, topLeft);
		image.setRGB(2, 0, topRight);
		int[][] expected = { // orientation: topLeft x, y, topRight x, y (width 3, height 2)
				{}, {0, 0, 2, 0}, {2, 0, 0, 0}, {2, 1, 0, 1}, {0, 1, 2, 1}, {0, 0, 0, 2}, {1, 0, 1, 2}, {1, 2, 1, 0}, {0, 2, 0, 0}};
		for (int o = 1; o <= 8; o++) {
			BufferedImage turned = ImageShrinker.upright(image, o);
			assertThat(turned.getWidth()).as("width, orientation %d", o).isEqualTo(o >= 5 ? 2 : 3);
			int[] e = expected[o];
			assertThat(turned.getRGB(e[0], e[1]) & 0xFFFFFF).as("top left, orientation %d", o).isEqualTo(topLeft);
			assertThat(turned.getRGB(e[2], e[3]) & 0xFFFFFF).as("top right, orientation %d", o).isEqualTo(topRight);
		}
	}

	@Test
	void readsTheOrientationTagInEitherByteOrder() {
		byte[] plain = jpeg(gradient(40, 30), 0.8f);

		assertThat(ExifOrientation.read(plain)).isEqualTo(1);
		assertThat(ExifOrientation.read(withOrientation(plain, 6, false))).isEqualTo(6);
		assertThat(ExifOrientation.read(withOrientation(plain, 8, true))).isEqualTo(8);
		assertThat(ExifOrientation.read(withOrientation(plain, 42, true))).as("not an orientation").isEqualTo(1);
		assertThat(ExifOrientation.read(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F, 0x00}))
				.as("segment longer than the file").isEqualTo(1);
		assertThat(ExifOrientation.read(TestImages.SMALL_PNG)).as("not a JPEG").isEqualTo(1);
	}

	// ---------- Refused ----------

	@Test
	void anImageWithTooManyPixelsIsRefusedBeforeDecoding() {
		byte[] huge = withPngSize(png(gradient(8, 8)), 20_000, 20_000);

		assertThatThrownBy(() -> ImageShrinker.shrink(huge, FileType.PNG, 800))
				.isInstanceOf(InvalidFileException.class)
				.hasMessage("The photo is 20000 × 20000 pixels, too large to process. Use one under 100 megapixels.");
	}

	@Test
	void aDamagedImageIsRefused() {
		byte[] cut = Arrays.copyOf(jpeg(gradient(400, 300), 0.8f), 20); // the header, then nothing

		assertThatThrownBy(() -> ImageShrinker.shrink(cut, FileType.JPEG, 800))
				.isInstanceOf(InvalidFileException.class)
				.hasMessage("The photo couldn't be read; it may be damaged. Save it again as JPEG or PNG and upload that.");
	}

	// ---------- Helpers ----------

	static String size(byte[] image) {
		BufferedImage i = read(image);
		return i.getWidth() + "x" + i.getHeight();
	}

	static boolean isRed(int rgb) {
		return (rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) < 80 && (rgb & 0xFF) < 80;
	}

	byte[] resource(String name) throws IOException {
		try (InputStream in = getClass().getResourceAsStream(name)) {
			return in.readAllBytes();
		}
	}

	/** The PNG with its header claiming another size (and a matching checksum): what a decompression bomb does. */
	static byte[] withPngSize(byte[] png, int width, int height) {
		byte[] b = png.clone();
		// signature (8), then the IHDR chunk: length (4), "IHDR" (4), width (4), height (4), ... , CRC after 13 data bytes
		putInt(b, 16, width);
		putInt(b, 20, height);
		CRC32 crc = new CRC32();
		crc.update(b, 12, 4 + 13);
		putInt(b, 29, (int) crc.getValue());
		return b;
	}

	static void putInt(byte[] b, int at, int value) {
		b[at] = (byte) (value >>> 24);
		b[at + 1] = (byte) (value >>> 16);
		b[at + 2] = (byte) (value >>> 8);
		b[at + 3] = (byte) value;
	}
}
