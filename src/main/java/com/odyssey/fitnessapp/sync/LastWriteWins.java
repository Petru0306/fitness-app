package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Push of childless, user-owned entities (nutrition and progress data): one last-write-wins
 * implementation instead of one per type. Aggregates with children (routines, sessions) have
 * their own in {@link SyncService}.
 */
@Component
class LastWriteWins {

    private final TombstoneService tombstoneService;

    LastWriteWins(TombstoneService tombstoneService) {
        this.tombstoneService = tombstoneService;
    }

    /**
     * Last-write-wins upsert of a childless entity owned by one user: an older change than the
     * stored one, or than the entity's deletion, is STALE; an equal one is a re-send (APPLIED).
     */
    <E extends SyncableEntity> SyncItemResult upsert(SyncEntityType type, User user, UUID id,
                                                             OffsetDateTime clientModifiedAt,
                                                             JpaRepository<E, UUID> repository,
                                                             Predicate<E> isOwn, String notOwnMessage,
                                                             Supplier<E> create, Consumer<E> apply) {
        OffsetDateTime modifiedAt = SyncService.clientTime(clientModifiedAt);
        Optional<E> existing = repository.findById(id);
        Optional<OffsetDateTime> deletedAt = Optional.empty();
        if (existing.isPresent()) {
            if (!isOwn.test(existing.get())) {
                return SyncItemResult.rejected(type, id, notOwnMessage);
            }
            if (!modifiedAt.isAfter(existing.get().getModifiedAt())) {
                return SyncService.notNewer(type, existing.get(), modifiedAt);
            }
        } else {
            deletedAt = tombstoneService.deletedAt(user.getId(), type, id);
            if (deletedAt.isPresent() && !modifiedAt.isAfter(deletedAt.get())) {
                tombstoneService.requestResend(user.getId(), type, id);
                return SyncItemResult.stale(type, id, "Deleted after this change");
            }
        }

        E entity = existing.orElseGet(create);
        apply.accept(entity);
        entity.markModified(modifiedAt);
        if (existing.isEmpty()) {
            repository.save(entity);
        }
        // Surfaces id clashes / constraint violations as this item's failure, translated.
        repository.flush();
        deletedAt.ifPresent(at -> tombstoneService.clear(user.getId(), type, id));
        return SyncItemResult.applied(type, id);
    }

    <E extends SyncableEntity> SyncItemResult delete(SyncEntityType type, User user, SyncDeletion dto,
                                                             JpaRepository<E, UUID> repository,
                                                             Predicate<E> isOwn, String notOwnMessage) {
        return delete(type, user, dto, repository, isOwn, notOwnMessage, entity -> {
        });
    }

    /** As above; {@code beforeDelete} runs on the stored entity just before it is removed. */
    <E extends SyncableEntity> SyncItemResult delete(SyncEntityType type, User user, SyncDeletion dto,
                                                     JpaRepository<E, UUID> repository,
                                                     Predicate<E> isOwn, String notOwnMessage,
                                                     Consumer<E> beforeDelete) {
        OffsetDateTime deletedAt = SyncService.clientTime(dto.deletedAt());
        Optional<E> existing = repository.findById(dto.id());
        if (existing.isPresent()) {
            E entity = existing.get();
            if (!isOwn.test(entity)) {
                return SyncItemResult.rejected(type, dto.id(), notOwnMessage);
            }
            if (entity.getModifiedAt().isAfter(deletedAt)) {
                entity.requestResend();
                return SyncItemResult.stale(type, dto.id(), "Changed after this deletion");
            }
            beforeDelete.accept(entity);
            repository.delete(entity);
            repository.flush();
        }
        tombstoneService.record(user.getId(), type, dto.id(), deletedAt);
        return SyncItemResult.applied(type, dto.id());
    }

}
