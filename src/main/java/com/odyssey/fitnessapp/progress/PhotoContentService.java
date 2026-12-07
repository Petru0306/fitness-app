package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.common.ConflictException;
import com.odyssey.fitnessapp.common.PayloadTooLargeException;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Upload and download of a progress photo's JPEG, for its owner only. */
@Service
public class PhotoContentService {

    private final ProgressPhotoRepository repository;
    private final PhotoStorage storage;
    private final int maxBytes;
    private final TransactionTemplate transaction;

    public PhotoContentService(ProgressPhotoRepository repository, PhotoStorage storage,
                               @Value("${app.photos.max-bytes}") int maxBytes,
                               PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.storage = storage;
        this.maxBytes = maxBytes;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public record Content(Path path, String sha256, int size) {
    }

    /**
     * Reads the body before touching the database (no connection is held during a slow upload),
     * then stores it. Idempotent: uploading the same picture again succeeds without changes.
     */
    public void upload(UUID userId, UUID photoId, InputStream body) {
        byte[] content = readAtMost(body, maxBytes);
        if (!isJpeg(content)) {
            throw new IllegalArgumentException("Content must be a JPEG image");
        }
        String sha256 = sha256(content);
        transaction.executeWithoutResult(status -> attach(userId, photoId, content, sha256));
    }

    private void attach(UUID userId, UUID photoId, byte[] content, String sha256) {
        ProgressPhoto photo = repository.findByIdAndUserId(photoId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Photo not found: " + photoId));
        if (photo.hasContent()) {
            if (!photo.getContentSha256().equals(sha256)) {
                throw new ConflictException("This photo already has a different picture");
            }
            if (storage.exists(userId, photoId)) return;
        }
        storage.write(userId, photoId, content);
        photo.attachContent(sha256, content.length);
    }

    @Transactional(readOnly = true)
    public Content download(UUID userId, UUID photoId) {
        ProgressPhoto photo = repository.findByIdAndUserId(photoId, userId)
                .filter(ProgressPhoto::hasContent)
                .filter(p -> storage.exists(userId, photoId))
                .orElseThrow(() -> new ResourceNotFoundException("Photo not found: " + photoId));
        return new Content(storage.path(userId, photoId), photo.getContentSha256(), photo.getContentSize());
    }

    /** Removes the file once the deletion of its metadata has committed (never before: it could roll back). */
    public void deleteAfterCommit(UUID userId, UUID photoId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(userId, photoId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(userId, photoId);
            }
        });
    }

    static boolean isJpeg(byte[] content) {
        return content.length > 3 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF;
    }

    private static byte[] readAtMost(InputStream body, int maxBytes) {
        try {
            byte[] content = body.readNBytes(maxBytes + 1);
            if (content.length > maxBytes) {
                throw new PayloadTooLargeException("A photo can be at most " + (maxBytes / (1024 * 1024)) + " MB");
            }
            return content;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the upload", e);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
