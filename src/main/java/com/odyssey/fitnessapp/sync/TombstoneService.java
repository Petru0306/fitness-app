package com.odyssey.fitnessapp.sync;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Every deletion of a synced entity, whether through the REST API or through sync, must be
 * recorded here, otherwise other devices never learn about it.
 */
@Service
@Transactional
public class TombstoneService {

    private final SyncTombstoneRepository repository;

    public TombstoneService(SyncTombstoneRepository repository) {
        this.repository = repository;
    }

    public void record(UUID userId, SyncEntityType entityType, UUID entityId, OffsetDateTime deletedAt) {
        repository.findByUserIdAndEntityTypeAndEntityId(userId, entityType, entityId)
                .ifPresentOrElse(
                        existing -> existing.moveDeletedAtTo(deletedAt),
                        () -> repository.save(new SyncTombstone(userId, entityType, entityId, deletedAt)));
    }

    public void recordNow(UUID userId, SyncEntityType entityType, UUID entityId) {
        record(userId, entityType, entityId, OffsetDateTime.now());
    }

    @Transactional(readOnly = true)
    public Optional<OffsetDateTime> deletedAt(UUID userId, SyncEntityType entityType, UUID entityId) {
        return repository.findByUserIdAndEntityTypeAndEntityId(userId, entityType, entityId)
                .map(SyncTombstone::getDeletedAt);
    }

    /** A client lost to this deletion (STALE): make sure its next pull delivers the deletion. */
    public void requestResend(UUID userId, SyncEntityType entityType, UUID entityId) {
        repository.findByUserIdAndEntityTypeAndEntityId(userId, entityType, entityId)
                .ifPresent(SyncTombstone::requestResend);
    }

    /** An entity re-created by an edit newer than its deletion is no longer deleted. */
    public void clear(UUID userId, SyncEntityType entityType, UUID entityId) {
        repository.findByUserIdAndEntityTypeAndEntityId(userId, entityType, entityId)
                .ifPresent(repository::delete);
    }
}
