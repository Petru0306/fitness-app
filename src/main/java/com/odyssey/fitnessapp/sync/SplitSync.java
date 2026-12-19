package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.workout.Split;
import com.odyssey.fitnessapp.workout.SplitRepository;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static com.odyssey.fitnessapp.sync.SyncEntityType.SPLIT;

/**
 * Push and pull of training plans. Routine ids are not checked against the user's routines: one may
 * have been deleted meanwhile on another phone, and refusing the split for it would lose the edit.
 * An id that isn't the user's simply matches nothing when the split is read.
 */
@Component
class SplitSync {

    private static final String NOT_OWN = "Not one of your splits";

    private final SplitRepository repository;
    private final LastWriteWins lww;

    SplitSync(SplitRepository repository, LastWriteWins lww) {
        this.repository = repository;
        this.lww = lww;
    }

    SyncItemResult upsert(User user, SyncSplit dto) {
        if (new HashSet<>(dto.routineIds()).size() != dto.routineIds().size()) {
            throw new IllegalArgumentException("A routine can appear only once in a split");
        }
        // The same clock check as modifiedAt: an activation from the future would stay the latest forever.
        OffsetDateTime activatedAt = dto.activatedAt() == null ? null : SyncService.clientTime(dto.activatedAt());
        return lww.upsert(SPLIT, user, dto.id(), dto.modifiedAt(), repository, split -> isOwn(split, user), NOT_OWN,
                () -> new Split(dto.id(), user),
                split -> split.update(dto.name(), dto.templateKey(), dto.routineIds(), activatedAt));
    }

    SyncItemResult delete(User user, SyncDeletion dto) {
        return lww.delete(SPLIT, user, dto, repository, split -> isOwn(split, user), NOT_OWN);
    }

    List<SyncSplit> changedSince(UUID userId, OffsetDateTime since) {
        return repository.findAllByUserIdAndUpdatedAtAfter(userId, since).stream()
                .map(s -> new SyncSplit(s.getId(), s.getName(), s.getTemplateKey(), s.getRoutineIds(),
                        s.getActivatedAt(), s.getModifiedAt()))
                .toList();
    }

    private static boolean isOwn(Split split, User user) {
        return split.getUser().getId().equals(user.getId());
    }
}
