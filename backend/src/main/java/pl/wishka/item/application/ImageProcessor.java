package pl.wishka.item.application;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.stereotype.Component;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;

/**
 * Turns an untrusted image file into a safe, small JPEG.
 *
 * <ol>
 *   <li>The real format is taken from the magic bytes, not the file name or Content-Type: JPEG, PNG, GIF, WebP only
 *       (no SVG, which could carry scripts).
 *   <li>Dimensions are read from the header <em>before</em> decoding; huge claims are refused (decompression bombs),
 *       big images are decoded subsampled.
 *   <li>EXIF orientation is applied, then the image is scaled to fit {@code maxSide} and drawn onto a white canvas.
 *   <li>It is re-encoded as JPEG, which drops all metadata (EXIF GPS, comments) and anything appended to the file
 *       (polyglots).
 * </ol>
 *
 * <p>Output is JPEG, not WebP: the JDK has no WebP encoder and adding a native one isn't worth it at 800 px.
 */
@Component
public class ImageProcessor {

    private static final int MAX_SIDE_CLAIM = 20_000;
    private static final float JPEG_QUALITY = 0.85f;

    private final ItemProperties properties;

    public ImageProcessor(ItemProperties properties) {
        this.properties = properties;
    }

    public record ProcessedImage(byte[] jpeg, int width, int height) {}

    enum Format {
        JPEG("jpeg"),
        PNG("png"),
        GIF("gif"),
        WEBP("webp");

        final String readerName;

        Format(String readerName) {
            this.readerName = readerName;
        }
    }

    public ProcessedImage process(byte[] data) {
        Format format = sniff(data);
        BufferedImage decoded = decode(data, format);
        int orientation = format == Format.JPEG ? ExifOrientation.read(data) : 1;
        BufferedImage oriented = ExifOrientation.apply(decoded, orientation);
        BufferedImage scaled = scaleToFit(oriented, properties.imageMaxSide());
        byte[] jpeg = encodeJpeg(scaled);
        return new ProcessedImage(jpeg, scaled.getWidth(), scaled.getHeight());
    }

    static Format sniff(byte[] d) {
        if (d.length > 3 && (d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xd8 && (d[2] & 0xff) == 0xff) {
            return Format.JPEG;
        }
        if (d.length > 8
                && (d[0] & 0xff) == 0x89
                && d[1] == 'P'
                && d[2] == 'N'
                && d[3] == 'G'
                && d[4] == 0x0d
                && d[5] == 0x0a) {
            return Format.PNG;
        }
        if (d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8') {
            return Format.GIF;
        }
        if (d.length > 12
                && d[0] == 'R'
                && d[1] == 'I'
                && d[2] == 'F'
                && d[3] == 'F'
                && d[8] == 'W'
                && d[9] == 'E'
                && d[10] == 'B'
                && d[11] == 'P') {
            return Format.WEBP;
        }
        throw new ApiException(ErrorCode.IMAGE_INVALID);
    }

    private BufferedImage decode(byte[] data, Format format) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format.readerName);
            if (input == null || !readers.hasNext()) {
                throw new ApiException(ErrorCode.IMAGE_INVALID);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0
                        || height <= 0
                        || width > MAX_SIDE_CLAIM
                        || height > MAX_SIDE_CLAIM
                        || (long) width * height > properties.imageMaxPixels()) {
                    throw new ApiException(ErrorCode.IMAGE_INVALID);
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(width, height) / (properties.imageMaxSide() * 2));
                param.setSourceSubsampling(step, step, 0, 0);
                BufferedImage image = reader.read(0, param);
                if (image == null) {
                    throw new ApiException(ErrorCode.IMAGE_INVALID);
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.IMAGE_INVALID);
        }
    }

    /** Halves the size while it is more than twice too big (quality), then one bicubic step to the target. */
    static BufferedImage scaleToFit(BufferedImage source, int maxSide) {
        double ratio = Math.min(1.0, (double) maxSide / Math.max(source.getWidth(), source.getHeight()));
        int targetWidth = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int targetHeight = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        BufferedImage current = source;
        int width = source.getWidth();
        int height = source.getHeight();
        while (width / 2 >= targetWidth && height / 2 >= targetHeight) {
            width /= 2;
            height /= 2;
            current = draw(current, width, height);
        }
        return draw(current, targetWidth, targetHeight);
    }

    /** Draws onto an opaque RGB canvas; transparent areas (PNG, GIF, WebP) become white. */
    private static BufferedImage draw(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    private static byte[] encodeJpeg(BufferedImage image) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No JPEG writer available");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("JPEG encoding failed", e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    /** Reads the EXIF orientation tag from a JPEG's APP1 segment and rotates/flips accordingly. */
    static final class ExifOrientation {

        private ExifOrientation() {}

        static int read(byte[] jpeg) {
            int pos = 2;
            while (pos + 4 < jpeg.length && (jpeg[pos] & 0xff) == 0xff) {
                int marker = jpeg[pos + 1] & 0xff;
                int length = ((jpeg[pos + 2] & 0xff) << 8) | (jpeg[pos + 3] & 0xff);
                if (marker == 0xda || length < 2) {
                    return 1; // start of scan: no EXIF before the image data
                }
                int start = pos + 4;
                if (marker == 0xe1
                        && start + 14 < jpeg.length
                        && jpeg[start] == 'E'
                        && jpeg[start + 1] == 'x'
                        && jpeg[start + 2] == 'i'
                        && jpeg[start + 3] == 'f') {
                    return orientationFromTiff(jpeg, start + 6, Math.min(jpeg.length, pos + 2 + length));
                }
                pos += 2 + length;
            }
            return 1;
        }

        private static int orientationFromTiff(byte[] b, int tiff, int end) {
            boolean little = b[tiff] == 'I';
            int ifd = tiff + readInt(b, tiff + 4, little);
            if (ifd + 2 > end || ifd < tiff) {
                return 1;
            }
            int entries = readShort(b, ifd, little);
            for (int i = 0; i < entries; i++) {
                int entry = ifd + 2 + i * 12;
                if (entry + 12 > end) {
                    return 1;
                }
                if (readShort(b, entry, little) == 0x0112) {
                    int value = readShort(b, entry + 8, little);
                    return value >= 1 && value <= 8 ? value : 1;
                }
            }
            return 1;
        }

        private static int readShort(byte[] b, int at, boolean little) {
            return little ? (b[at] & 0xff) | (b[at + 1] & 0xff) << 8 : (b[at] & 0xff) << 8 | (b[at + 1] & 0xff);
        }

        private static int readInt(byte[] b, int at, boolean little) {
            return little
                    ? (b[at] & 0xff) | (b[at + 1] & 0xff) << 8 | (b[at + 2] & 0xff) << 16 | (b[at + 3] & 0xff) << 24
                    : (b[at] & 0xff) << 24 | (b[at + 1] & 0xff) << 16 | (b[at + 2] & 0xff) << 8 | (b[at + 3] & 0xff);
        }

        static BufferedImage apply(BufferedImage image, int orientation) {
            if (orientation <= 1 || orientation > 8) {
                return image;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            boolean swap = orientation >= 5;
            AffineTransform t = new AffineTransform();
            switch (orientation) {
                case 2 -> t.scale(-1, 1);
                case 3 -> t.rotate(Math.PI);
                case 4 -> t.scale(1, -1);
                case 5 -> {
                    t.rotate(Math.PI / 2);
                    t.scale(1, -1);
                }
                case 6 -> t.rotate(Math.PI / 2);
                case 7 -> {
                    t.rotate(-Math.PI / 2);
                    t.scale(1, -1);
                }
                case 8 -> t.rotate(-Math.PI / 2);
                default -> {
                    return image;
                }
            }
            int newW = swap ? h : w;
            int newH = swap ? w : h;
            // Move the transformed image back into view: map the source corners and shift by the minimum.
            java.awt.geom.Rectangle2D bounds =
                    t.createTransformedShape(new java.awt.Rectangle(0, 0, w, h)).getBounds2D();
            AffineTransform shift = AffineTransform.getTranslateInstance(-bounds.getX(), -bounds.getY());
            shift.concatenate(t);
            BufferedImage target = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = target.createGraphics();
            try {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, newW, newH);
                g.drawImage(image, shift, null);
            } finally {
                g.dispose();
            }
            return target;
        }
    }
}
