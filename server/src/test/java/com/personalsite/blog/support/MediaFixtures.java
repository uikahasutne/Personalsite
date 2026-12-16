package com.personalsite.blog.support;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * Deterministic test image builders for the T07M media tests. No binary fixtures are committed.
 */
public final class MediaFixtures {

    private MediaFixtures() {
    }

    public static byte[] png(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        return encode(image, "png");
    }

    public static byte[] pngWithTextChunk(int width, int height, String marker) {
        byte[] base = png(width, height, new Color(0x93, 0x81, 0xC9));
        // PNG signature (8) + IHDR chunk (4 length + 4 type + 13 data + 4 crc = 25) = 33.
        int afterIhdr = 33;
        byte[] chunk = pngChunk("tEXt", ("Comment\0" + marker).getBytes(StandardCharsets.ISO_8859_1));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(base, 0, afterIhdr);
        out.write(chunk, 0, chunk.length);
        out.write(base, afterIhdr, base.length - afterIhdr);
        return out.toByteArray();
    }

    public static byte[] jpeg(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(0xF1, 0xEC, 0xFA));
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(new Color(0x21, 0x1B, 0x35));
            graphics.fillRect(0, 0, Math.max(1, width / 2), Math.max(1, height / 2));
        } finally {
            graphics.dispose();
        }
        return encode(image, "jpeg");
    }

    public static byte[] jpegWithComment(String marker) {
        byte[] base = jpeg(4, 3);
        byte[] markerBytes = marker.getBytes(StandardCharsets.ISO_8859_1);
        int segmentLength = markerBytes.length + 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8); // SOI
        out.write(0xFF);
        out.write(0xFE); // COM segment
        out.write((segmentLength >> 8) & 0xFF);
        out.write(segmentLength & 0xFF);
        out.write(markerBytes, 0, markerBytes.length);
        out.write(base, 2, base.length - 2);
        return out.toByteArray();
    }

    public static byte[] gif() {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        return encode(image, "gif");
    }

    public static byte[] bmp() {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        return encode(image, "bmp");
    }

    /**
     * Minimal PNG header-only payload with a valid IHDR CRC. Readers can inspect dimensions
     * without decoding pixel data, which lets limits tests stay memory-friendly.
     */
    public static byte[] pngHeaderOnly(int width, int height) {
        ByteArrayOutputStream ihdr = new ByteArrayOutputStream();
        writeInt(ihdr, width);
        writeInt(ihdr, height);
        ihdr.write(8); // bit depth
        ihdr.write(2); // color type RGB
        ihdr.write(0); // compression
        ihdr.write(0); // filter
        ihdr.write(0); // interlace
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x89);
        out.write(0x50);
        out.write(0x4E);
        out.write(0x47);
        out.write(0x0D);
        out.write(0x0A);
        out.write(0x1A);
        out.write(0x0A);
        byte[] chunk = pngChunk("IHDR", ihdr.toByteArray());
        out.write(chunk, 0, chunk.length);
        return out.toByteArray();
    }

    public static byte[] invalidText() {
        return "this is plain text, not an image".getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] svg() {
        return ("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\">"
                + "<script>alert(1)</script></svg>").getBytes(StandardCharsets.UTF_8);
    }

    public static boolean containsAscii(byte[] bytes, String marker) {
        byte[] needle = marker.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i <= bytes.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static byte[] encode(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, out)) {
                throw new IllegalStateException("No image writer for " + format);
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to build image fixture", ex);
        }
    }

    private static byte[] pngChunk(String type, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt(out, data.length);
        byte[] typeBytes = type.getBytes(StandardCharsets.ISO_8859_1);
        out.write(typeBytes, 0, typeBytes.length);
        out.write(data, 0, data.length);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeInt(out, (int) crc.getValue());
        return out.toByteArray();
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }
}
