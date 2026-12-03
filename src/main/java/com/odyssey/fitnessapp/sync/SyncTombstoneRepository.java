package com.odyssey.fitnessapp.sync;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SyncTombstoneRepository extends JpaRepository<SyncTombstone, UUID> {

    Optional<SyncTombstone> findByUserIdAndEntityTypeAndEntityId(UUID userId, SyncEntityType entityType, UUID entityId);

    List<SyncTombstone> findAllByUserIdAndRecordedAtAfter(UUID userId, OffsetDateTime since);
}
