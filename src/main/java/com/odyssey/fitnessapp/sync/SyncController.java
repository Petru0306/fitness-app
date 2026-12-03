package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

/**
 * Sync API for offline-first clients. A client pushes its outbox first, then pulls with the
 * cursor from its previous pull (none on first launch). See specificatii-app-fitness.md, section 7.
 */
@RestController
@RequestMapping("/api/sync")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping("/push")
    public SyncPushResponse push(@AuthenticationPrincipal UserPrincipal principal,
                                 @Valid @RequestBody SyncPushRequest request) {
        return syncService.push(principal.getUser(), request);
    }

    @GetMapping("/pull")
    public SyncPullResponse pull(@AuthenticationPrincipal UserPrincipal principal,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime since) {
        return syncService.pull(principal.getId(), since);
    }
}
