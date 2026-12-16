package com.personalsite.blog.media.service;

import com.personalsite.blog.common.error.ApiException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

/**
 * Validates uploaded image bytes and re-encodes them into a clean normalized image.
 *
 * Only real PNG/JPEG content is accepted (detected by ImageIO, never by filename or client
 * Content-Type). Header dimensions are checked before decoding to avoid decompression bombs.
 * Decoded pixels are redrawn onto a fresh canvas and written without metadata so EXIF/COM/tEXt
 * and other source metadata are removed.
 */
public final class ImageNormalizer {

    public static final long MAX_BYTES = 8L * 1024 * 1024;
    public static final int MAX_SIDE = 8192;
    public static final long MAX_PIXELS = 20_000_000L;

    private ImageNormalizer() {
    }

    public record NormalizedImage(String mimeType, byte[] bytes, int width, int height) {
    }

    public static NormalizedImage normalize(byte[] original) {
        if (original == null || original.length == 0) {
            throw ApiException.invalidImage();
        }
        if (original.length > MAX_BYTES) {
            throw ApiException.fileTooLarge();
        }
        try (MemoryCacheImageInputStream input =
                     new MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw ApiException.invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                String kind = normalizeFormat(reader.getFormatName());
                if (kind == null) {
                    throw ApiException.invalidImage();
                }
                // Ignore source metadata completely; only pixels are used.
                reader.setInput(input, true, true);
                int headerWidth = reader.getWidth(0);
                int headerHeight = reader.getHeight(0);
                validateDimensions(headerWidth, headerHeight);

                BufferedImage source = reader.read(0);
                if (source == null) {
                    throw ApiException.invalidImage();
                }
                int width = source.getWidth();
                int height = source.getHeight();
                validateDimensions(width, height);

                BufferedImage normalized = redraw(source, kind);
                byte[] encoded = encode(normalized, kind);
                if (encoded.length == 0) {
                    throw ApiException.invalidImage();
                }
                if (encoded.length > MAX_BYTES) {
                    throw ApiException.fileTooLarge();
                }
                String mimeType = "png".equals(kind) ? "image/png" : "image/jpeg";
                return new NormalizedImage(mimeType, encoded, width, height);
            } catch (ApiException ex) {
                throw ex;
            } catch (Exception ex) {
                // Malformed image data must never leak decoder details.
                throw ApiException.invalidImage();
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw ApiException.invalidImage();
        }
    }

    private static String normalizeFormat(String formatName) {
        if (formatName == null) {
            return null;
        }
        String lower = formatName.trim().toLowerCase(Locale.ROOT);
        if ("png".equals(lower)) {
            return "png";
        }
        if ("jpeg".equals(lower) || "jpg".equals(lower)) {
            return "jpeg";
        }
        return null;
    }

    private static void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE
                || (long) width * (long) height > MAX_PIXELS) {
            throw ApiException.invalidImage();
        }
    }

    private static BufferedImage redraw(BufferedImage source, String kind) {
        int width = source.getWidth();
        int height = source.getHeight();
        boolean alpha = "png".equals(kind) && source.getColorModel() != null && source.getColorModel().hasAlpha();
        int imageType = alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage canvas = new BufferedImage(width, height, imageType);
        Graphics2D graphics = canvas.createGraphics();
        try {
            if (!alpha) {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, width, height);
            }
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return canvas;
    }

    private static byte[] encode(BufferedImage image, String kind) throws IOException {
        String formatName = "png".equals(kind) ? "png" : "jpeg";
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(formatName);
        if (!writers.hasNext()) {
            throw new IOException("No image writer available");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ImageOutputStream output = new MemoryCacheImageOutputStream(buffer)) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if ("jpeg".equals(kind) && param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.92f);
            }
            // metadata is intentionally null: decoded pixels are written without any source metadata.
            writer.write(null, new IIOImage(image, null, null), param);
            output.flush();
        } finally {
            writer.dispose();
        }
        return buffer.toByteArray();
    }
}
