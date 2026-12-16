package com.personalsite.blog.media.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.support.MediaFixtures;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageNormalizerTest {

    @Test
    void normalizesPngAndStripsTextMetadata() throws Exception {
        byte[] original = MediaFixtures.pngWithTextChunk(3, 2, "T07M-PNG-META-MARKER");
        assertTrue(MediaFixtures.containsAscii(original, "T07M-PNG-META-MARKER"), "fixture carries metadata");

        ImageNormalizer.NormalizedImage normalized = ImageNormalizer.normalize(original);

        assertEquals("image/png", normalized.mimeType());
        assertEquals(3, normalized.width());
        assertEquals(2, normalized.height());
        assertFalse(MediaFixtures.containsAscii(normalized.bytes(), "T07M-PNG-META-MARKER"),
                "normalized PNG must not retain source metadata");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(normalized.bytes()));
        assertNotNull(decoded);
        assertEquals(3, decoded.getWidth());
        assertEquals(2, decoded.getHeight());
    }

    @Test
    void normalizesJpegAndStripsCommentMetadata() throws Exception {
        byte[] original = MediaFixtures.jpegWithComment("T07M-JPEG-COMMENT-MARKER");
        assertTrue(MediaFixtures.containsAscii(original, "T07M-JPEG-COMMENT-MARKER"), "fixture carries metadata");

        ImageNormalizer.NormalizedImage normalized = ImageNormalizer.normalize(original);

        assertEquals("image/jpeg", normalized.mimeType());
        assertEquals(4, normalized.width());
        assertEquals(3, normalized.height());
        assertFalse(MediaFixtures.containsAscii(normalized.bytes(), "T07M-JPEG-COMMENT-MARKER"),
                "normalized JPEG must not retain source metadata");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(normalized.bytes()));
        assertNotNull(decoded);
        assertEquals(4, decoded.getWidth());
        assertEquals(3, decoded.getHeight());
    }

    @Test
    void rejectsFakeAndUnsupportedImageContent() {
        assertInvalid(MediaFixtures.invalidText());
        assertInvalid(MediaFixtures.svg());
        assertInvalid(MediaFixtures.gif());
        assertInvalid(MediaFixtures.bmp());
        assertInvalid(new byte[0]);
        assertInvalid(null);
    }

    @Test
    void enforcesByteLimitAndDecodedFormatRules() {
        byte[] oversized = new byte[(int) ImageNormalizer.MAX_BYTES + 1];
        ApiException tooLarge = assertThrows(ApiException.class, () -> ImageNormalizer.normalize(oversized));
        assertEquals(413, tooLarge.getStatus().value());
        assertEquals("FILE_TOO_LARGE", tooLarge.getCode());
    }

    @Test
    void enforcesSideAndTotalPixelLimitsBeforeDecoding() {
        // A real image at the exact maximum side is accepted.
        byte[] maxSide = MediaFixtures.png(ImageNormalizer.MAX_SIDE, 1, java.awt.Color.BLACK);
        ImageNormalizer.NormalizedImage accepted = ImageNormalizer.normalize(maxSide);
        assertEquals(ImageNormalizer.MAX_SIDE, accepted.width());
        assertEquals(1, accepted.height());

        assertInvalid(MediaFixtures.png(ImageNormalizer.MAX_SIDE + 1, 1, java.awt.Color.BLACK));
        // Header-only images exceed 8192 side or 20M pixels; rejected before pixel decoding.
        assertInvalid(MediaFixtures.pngHeaderOnly(8193, 1));
        assertInvalid(MediaFixtures.pngHeaderOnly(5000, 4001));
    }

    private static void assertInvalid(byte[] bytes) {
        ApiException error = assertThrows(ApiException.class, () -> ImageNormalizer.normalize(bytes));
        assertEquals(400, error.getStatus().value());
        assertEquals("INVALID_IMAGE", error.getCode());
    }
}
