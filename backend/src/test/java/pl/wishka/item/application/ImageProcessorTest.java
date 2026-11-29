package pl.wishka.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;

class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor(new ItemProperties(
            5, 800, DataSize.ofMegabytes(5), DataSize.ofMegabytes(10), 40_000_000, Duration.ofHours(24)));

    @Test
    void resizesToFitAndOutputsJpeg() throws IOException {
        byte[] png = encode(image(2400, 1200, Color.RED), "png");

        ImageProcessor.ProcessedImage result = processor.process(png);

        assertThat(result.width()).isEqualTo(800);
        assertThat(result.height()).isEqualTo(400);
        assertThat(ImageProcessor.sniff(result.jpeg())).isEqualTo(ImageProcessor.Format.JPEG);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.jpeg()));
        assertThat(decoded.getWidth()).isEqualTo(800);
    }

    @Test
    void smallImagesAreNotEnlarged() throws IOException {
        ImageProcessor.ProcessedImage result = processor.process(encode(image(120, 90, Color.BLUE), "jpeg"));

        assertThat(result.width()).isEqualTo(120);
        assertThat(result.height()).isEqualTo(90);
    }

    @Test
    void transparentPngBecomesWhiteNotBlack() throws IOException {
        BufferedImage transparent = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);

        ImageProcessor.ProcessedImage result = processor.process(encode(transparent, "png"));

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.jpeg()));
        Color pixel = new Color(decoded.getRGB(5, 5));
        assertThat(pixel.getRed()).isGreaterThan(240);
    }

    @Test
    void textFilesAreRefused() {
        assertInvalid("hello, I am not a picture".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void svgIsRefusedEvenThoughBrowsersShowIt() {
        assertInvalid("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void jpegHeaderFollowedByGarbageIsRefused() {
        byte[] fake = new byte[512];
        fake[0] = (byte) 0xff;
        fake[1] = (byte) 0xd8;
        fake[2] = (byte) 0xff;
        assertInvalid(fake);
    }

    @Test
    void polyglotLosesItsPayload() throws IOException {
        byte[] gif = encode(image(40, 40, Color.GREEN), "gif");
        byte[] payload = "<script>alert(document.cookie)</script>".getBytes(StandardCharsets.UTF_8);
        byte[] polyglot = ByteBuffer.allocate(gif.length + payload.length)
                .put(gif)
                .put(payload)
                .array();

        byte[] stored = processor.process(polyglot).jpeg();

        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("<script>");
    }

    @Test
    void decompressionBombIsRefusedBeforeDecoding() throws IOException {
        byte[] png = encode(image(10, 10, Color.WHITE), "png");
        byte[] bomb = withPngSize(png, 30_000, 30_000);

        assertInvalid(bomb);
    }

    @Test
    void exifOrientationIsApplied() throws IOException {
        byte[] jpeg = encode(image(200, 100, Color.ORANGE), "jpeg");
        byte[] rotated = withExifOrientation(jpeg, 6); // "rotate 90° clockwise to display"

        ImageProcessor.ProcessedImage result = processor.process(rotated);

        assertThat(ImageProcessor.ExifOrientation.read(rotated)).isEqualTo(6);
        assertThat(result.width()).isEqualTo(100);
        assertThat(result.height()).isEqualTo(200);
    }

    @Test
    void readsWebp() {
        // 1x1 lossless WebP
        byte[] webp = java.util.Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");

        ImageProcessor.ProcessedImage result = processor.process(webp);

        assertThat(result.width()).isEqualTo(1);
    }

    private void assertInvalid(byte[] data) {
        assertThatThrownBy(() -> processor.process(data))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.IMAGE_INVALID);
    }

    private static BufferedImage image(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, out)).as(format + " writer").isTrue();
        return out.toByteArray();
    }

    /** Rewrites the IHDR width/height (and its CRC) so the header claims a huge image. */
    private static byte[] withPngSize(byte[] png, int width, int height) {
        byte[] copy = png.clone();
        ByteBuffer buffer = ByteBuffer.wrap(copy);
        buffer.putInt(16, width);
        buffer.putInt(20, height);
        CRC32 crc = new CRC32();
        crc.update(copy, 12, 17); // "IHDR" + 13 data bytes
        buffer.putInt(29, (int) crc.getValue());
        return copy;
    }

    /** Inserts a minimal big-endian EXIF APP1 segment with one Orientation entry right after SOI. */
    private static byte[] withExifOrientation(byte[] jpeg, int orientation) {
        ByteBuffer tiff = ByteBuffer.allocate(8 + 2 + 12 + 4);
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8);
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0112)
                .putShort((short) 3)
                .putInt(1)
                .putShort((short) orientation)
                .putShort((short) 0);
        tiff.putInt(0);
        byte[] exifHeader = {'E', 'x', 'i', 'f', 0, 0};
        int length = 2 + exifHeader.length + tiff.capacity();
        ByteBuffer out = ByteBuffer.allocate(jpeg.length + 2 + length);
        out.put(jpeg, 0, 2);
        out.put((byte) 0xff).put((byte) 0xe1).putShort((short) length);
        out.put(exifHeader).put(tiff.array());
        out.put(jpeg, 2, jpeg.length - 2);
        return out.array();
    }
}
