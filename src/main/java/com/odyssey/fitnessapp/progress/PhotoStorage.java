package com.odyssey.fitnessapp.progress;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;

/**
 * Progress photos on the server's disk: {@code <dir>/<userId>/<photoId>.jpg}, readable only by the
 * server's OS user. Never served statically: only through the authenticated photo API. Paths
 * are built from UUIDs only, so a request can't reach outside the directory.
 */
@Component
public class PhotoStorage {

    private final Path root;

    public PhotoStorage(@Value("${app.photos.dir}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        createPrivateDirectory(root);
    }

    Path path(UUID userId, UUID photoId) {
        return root.resolve(userId.toString()).resolve(photoId + ".jpg");
    }

    /** Writes atomically: a reader never sees a half-written file. */
    void write(UUID userId, UUID photoId, byte[] content) {
        Path target = path(userId, photoId);
        try {
            createPrivateDirectory(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), photoId.toString(), ".part");
            try {
                Files.write(temp, content);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store photo " + photoId, e);
        }
    }

    boolean exists(UUID userId, UUID photoId) {
        return Files.isRegularFile(path(userId, photoId));
    }

    void delete(UUID userId, UUID photoId) {
        try {
            Files.deleteIfExists(path(userId, photoId));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not delete photo " + photoId, e);
        }
    }

    private static void createPrivateDirectory(Path dir) {
        try {
            if (Files.isDirectory(dir)) return;
            if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                Files.createDirectories(dir, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            } else {
                Files.createDirectories(dir);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create photo directory " + dir, e);
        }
    }
}
