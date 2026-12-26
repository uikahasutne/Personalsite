package com.personalsite.blog.media.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.domain.MediaAsset;
import com.personalsite.blog.media.dto.Media;
import com.personalsite.blog.media.mapper.MediaMapper;
import com.personalsite.blog.media.storage.StorageException;
import com.personalsite.blog.media.storage.StorageObjectExistsException;
import com.personalsite.blog.media.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Media metadata + normalized object lifecycle. The database stores stable metadata and a random
 * storage key; binary payloads are written through {@link StorageService}. Disk paths are never
 * returned or logged.
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    public static final String URL_PREFIX = "/api/v1/media/";
    private static final Pattern KEY_PATTERN = Pattern.compile("^[0-9a-f]{32}$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ORIGINAL_NAME_CHARS = 255;
    private static final int MAX_QUERY_CHARS = 100;
    private static final int MAX_KEY_ATTEMPTS = 5;

    private final MediaMapper mediaMapper;
    private final StorageService storageService;
    private final List<MediaReferenceChecker> referenceCheckers;
    private final MediaCleanupService cleanupService;

    public MediaService(MediaMapper mediaMapper, StorageService storageService,
                        List<MediaReferenceChecker> referenceCheckers,
                        MediaCleanupService cleanupService) {
        this.mediaMapper = mediaMapper;
        this.storageService = storageService;
        this.referenceCheckers = referenceCheckers == null ? List.of() : List.copyOf(referenceCheckers);
        this.cleanupService = cleanupService;
    }

    public record StoredMedia(String mimeType, byte[] bytes) {
    }

    private static void validateFolder(String folder) {
        if (folder == null || !java.util.Set.of("OTHER","COVER","ARTICLE","NOTE","MOMENT").contains(folder))
            throw ApiException.validation();
    }

    @Transactional
    public void move(String id, String folder) {
        validateFolder(folder);
        if (mediaMapper.move(RequestParams.requiredId(id), folder) == 0) throw ApiException.mediaNotFound();
    }

    public Media upload(String rawOriginalName, byte[] originalBytes) {
        return upload(rawOriginalName, originalBytes, "OTHER");
    }

    public Media upload(String rawOriginalName, byte[] originalBytes, String folder) {
        validateFolder(folder);
        String originalName = sanitizeOriginalName(rawOriginalName);
        if (originalBytes == null || originalBytes.length == 0) {
            throw ApiException.invalidImage();
        }
        if (originalBytes.length > ImageNormalizer.MAX_BYTES) {
            throw ApiException.fileTooLarge();
        }
        ImageNormalizer.NormalizedImage normalized = ImageNormalizer.normalize(originalBytes);
        LocalDateTime now = nowUtc();

        MediaAsset asset = new MediaAsset();
        asset.setOriginalName(originalName);
        asset.setMimeType(normalized.mimeType());
        asset.setSizeBytes((long) normalized.bytes().length);
        asset.setFolder(folder);
        asset.setWidth(normalized.width());
        asset.setHeight(normalized.height());
        asset.setCreatedAt(now);

        for (int attempt = 0; attempt < MAX_KEY_ATTEMPTS; attempt++) {
            String key = generateKey();
            try {
                storageService.put(key, normalized.bytes());
            } catch (StorageObjectExistsException collision) {
                // Extremely unlikely random collision: pick another key, never overwrite.
                continue;
            } catch (StorageException ex) {
                log.error("media storage write failed error={}", ex.getClass().getSimpleName());
                throw ApiException.internalError();
            }
            asset.setStorageKey(key);
            try {
                int inserted = mediaMapper.insertMedia(asset);
                if (inserted != 1 || asset.getId() == null) {
                    throw new IllegalStateException("Media metadata insert returned no row");
                }
            } catch (DuplicateKeyException ex) {
                compensateDelete(key);
                asset.setId(null);
                continue;
            } catch (RuntimeException ex) {
                compensateDelete(key);
                asset.setId(null);
                log.error("media metadata insert failed error={}", ex.getClass().getSimpleName());
                if (ex instanceof ApiException apiException) {
                    throw apiException;
                }
                throw ApiException.internalError();
            }
            return toMedia(asset);
        }
        throw ApiException.internalError();
    }

    @Transactional(readOnly = true)
    public PageResponse<Media> list(String pageRaw, String sizeRaw, String qRaw) {
        return list(pageRaw, sizeRaw, qRaw, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<Media> list(String pageRaw, String sizeRaw, String qRaw, String folder) {
        if (folder != null) validateFolder(folder);
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        String qLike = buildQueryLike(qRaw);
        long total = mediaMapper.countMediaPage(folder, qLike);
        List<MediaAsset> rows = total == 0
                ? List.of()
                : mediaMapper.selectMediaPage(folder, qLike, size, (long) (page - 1) * size);
        List<Media> items = rows.stream().map(MediaService::toMedia).toList();
        return new PageResponse<>(items, page, size, total);
    }

    public StoredMedia load(String key, boolean admin) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw ApiException.mediaNotFound();
        }
        MediaAsset asset = mediaMapper.selectMediaByStorageKey(key);
        if (asset == null || (!admin && mediaMapper.requiresPrivateAccess(mediaUrl(key)))) {
            throw ApiException.mediaNotFound();
        }
        byte[] bytes;
        try {
            bytes = storageService.get(key);
        } catch (StorageException ex) {
            log.error("media storage read failed key={} error={}", key, ex.getClass().getSimpleName());
            throw ApiException.internalError();
        }
        if (bytes == null) {
            log.warn("media payload missing key={}", key);
            throw ApiException.mediaNotFound();
        }
        return new StoredMedia(asset.getMimeType(), bytes);
    }

    /**
     * Deletes metadata and schedules the stored object for deletion only after the transaction
     * commits. The media row is locked before references are checked so concurrent settings or
     * article writes that add references cannot commit a dangling URL (they lock the same media
     * rows via {@link MediaReferenceGuard}). If the transaction rolls back, the file is
     * untouched; if the post-commit object delete fails, the persisted cleanup task remains.
     */
    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        MediaAsset asset = mediaMapper.selectMediaByIdForUpdate(id);
        if (asset == null) {
            throw ApiException.mediaNotFound();
        }
        String key = asset.getStorageKey();
        String url = mediaUrl(key);
        for (MediaReferenceChecker checker : referenceCheckers) {
            if (checker.isReferenced(key, url)) {
                throw ApiException.mediaInUse();
            }
        }
        int deleted = mediaMapper.deleteMediaById(id);
        if (deleted != 1) {
            throw ApiException.mediaNotFound();
        }
        cleanupService.enqueue(key, nowUtc());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanupService.cleanupAfterCommit(key);
                }
            });
        } else {
            // Direct unit-level invocation without a Spring transaction: metadata mutation is
            // immediately applied, so perform the cleanup right away.
            cleanupService.cleanupAfterCommit(key);
        }
    }

    public static String mediaUrl(String key) {
        return URL_PREFIX + key;
    }

    private static Media toMedia(MediaAsset asset) {
        return new Media(
                String.valueOf(asset.getId()),
                asset.getOriginalName(),
                asset.getMimeType(),
                asset.getSizeBytes() == null ? 0L : asset.getSizeBytes(),
                asset.getWidth() == null ? 0 : asset.getWidth(),
                asset.getHeight() == null ? 0 : asset.getHeight(),
                mediaUrl(asset.getStorageKey()),
                toInstant(asset.getCreatedAt()), asset.getFolder());
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static String sanitizeOriginalName(String raw) {
        if (raw == null) {
            throw ApiException.validation();
        }
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                throw ApiException.validation();
            }
        }
        int slash = Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\'));
        String base = slash >= 0 ? raw.substring(slash + 1) : raw;
        base = base.strip();
        if (base.isEmpty() || ".".equals(base) || "..".equals(base)
                || RequestParams.charCount(base) > MAX_ORIGINAL_NAME_CHARS) {
            throw ApiException.validation();
        }
        return base;
    }

    private static String buildQueryLike(String qRaw) {
        if (qRaw == null) {
            return null;
        }
        String q = qRaw.strip();
        if (q.isEmpty()) {
            return null;
        }
        if (RequestParams.charCount(q) > MAX_QUERY_CHARS) {
            throw ApiException.validation();
        }
        StringBuilder escaped = new StringBuilder(q.length());
        for (int i = 0; i < q.length(); i++) {
            char c = q.charAt(i);
            if (c == '!' || c == '%' || c == '_') {
                escaped.append('!');
            }
            escaped.append(c);
        }
        return escaped.toString();
    }

    private static String generateKey() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private void compensateDelete(String key) {
        try {
            storageService.delete(key);
        } catch (RuntimeException ex) {
            log.error("media compensation delete failed key={} error={}", key, ex.getClass().getSimpleName());
        }
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }
}
