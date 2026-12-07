package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;

/**
 * The JPEG of a progress photo. The photo's metadata must have been synced first
 * ({@code /api/sync/push}); its content is then uploaded once and never changes.
 */
@RestController
@RequestMapping("/api/photos/{id}/content")
public class PhotoContentController {

    private final PhotoContentService service;

    public PhotoContentController(PhotoContentService service) {
        this.service = service;
    }

    @PutMapping(consumes = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Void> upload(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id,
                                       InputStream body) {
        service.upload(principal.getId(), id, body);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<Resource> download(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        PhotoContentService.Content content = service.download(principal.getId(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .contentLength(content.size())
                .eTag(content.sha256())
                // Private: a body photo must never sit in a shared cache. Immutable: content never changes.
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable())
                .body(new FileSystemResource(content.path()));
    }
}
