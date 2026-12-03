package com.odyssey.fitnessapp.sync;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Remembers a hard-deleted synced entity; see V13__add_sync_support.sql. */
@Entity
@Table(name = "sync_tombstones")
public class SyncTombstone {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @NotNull
    @Column(name = "entity_type", nullable = false, updatable = false, length = 20)
    private SyncEntityType entityType;

    @NotNull
    @Column(name = "entity_id", nullable = false, updatable = false)
    private UUID entityId;

    /** Client-clock time of the deletion, compared against {@code modified_at} (last-write-wins). */
    @NotNull
    @Column(name = "deleted_at", nullable = false)
    private OffsetDateTime deletedAt;

    /** Server-clock time the deletion was recorded: the pull cursor. */
    @UpdateTimestamp
    @Column(name = "recorded_at", nullable = false)
    private OffsetDateTime recordedAt;

    protected SyncTombstone() {
    }

    SyncTombstone(UUID userId, SyncEntityType entityType, UUID entityId, OffsetDateTime deletedAt) {
        this.userId = userId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.deletedAt = deletedAt;
    }

    void moveDeletedAtTo(OffsetDateTime deletedAt) {
        if (deletedAt.isAfter(this.deletedAt)) {
            this.deletedAt = deletedAt;
        }
    }

    /** See {@link com.odyssey.fitnessapp.common.SyncableEntity#requestResend()}. */
    void requestResend() {
        this.recordedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public SyncEntityType getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public OffsetDateTime getDeletedAt() {
        return deletedAt;
    }

    public OffsetDateTime getRecordedAt() {
        return recordedAt;
    }
}
