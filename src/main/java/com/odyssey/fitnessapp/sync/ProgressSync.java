package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.progress.BodyMeasurement;
import com.odyssey.fitnessapp.progress.BodyMeasurementRepository;
import com.odyssey.fitnessapp.progress.MeasurementType;
import com.odyssey.fitnessapp.progress.MeasurementTypeRepository;
import com.odyssey.fitnessapp.progress.MeasurementUnit;
import com.odyssey.fitnessapp.progress.PhotoContentService;
import com.odyssey.fitnessapp.progress.Pose;
import com.odyssey.fitnessapp.progress.ProgressPhoto;
import com.odyssey.fitnessapp.progress.ProgressPhotoRepository;
import com.odyssey.fitnessapp.user.User;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static com.odyssey.fitnessapp.sync.SyncEntityType.MEASUREMENT;
import static com.odyssey.fitnessapp.sync.SyncEntityType.MEASUREMENT_TYPE;
import static com.odyssey.fitnessapp.sync.SyncEntityType.PHOTO;

/** Push and pull of measurement types, measurements and progress photo metadata. */
@Component
class ProgressSync {

    private final MeasurementTypeRepository typeRepository;
    private final BodyMeasurementRepository measurementRepository;
    private final ProgressPhotoRepository photoRepository;
    private final PhotoContentService photoContent;
    private final LastWriteWins lww;

    ProgressSync(MeasurementTypeRepository typeRepository,
                 BodyMeasurementRepository measurementRepository,
                 ProgressPhotoRepository photoRepository,
                 PhotoContentService photoContent,
                 LastWriteWins lww) {
        this.typeRepository = typeRepository;
        this.measurementRepository = measurementRepository;
        this.photoRepository = photoRepository;
        this.photoContent = photoContent;
        this.lww = lww;
    }

    // ------------------------------------------------------------------ push

    SyncItemResult upsertType(User user, SyncMeasurementType dto) {
        MeasurementUnit unit = MeasurementUnit.fromDbValue(dto.unit());
        return lww.upsert(MEASUREMENT_TYPE, user, dto.id(), dto.modifiedAt(), typeRepository,
                type -> type.isOwnedBy(user.getId()), "Not one of your measurement types",
                () -> MeasurementType.custom(dto.id(), user, dto.name(), unit),
                type -> type.update(dto.name(), unit));
    }

    SyncItemResult upsertMeasurement(User user, SyncMeasurement dto) {
        MeasurementType type = typeRepository.findVisible(dto.typeId(), user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Measurement type not found: " + dto.typeId()));
        return lww.upsert(MEASUREMENT, user, dto.id(), dto.modifiedAt(), measurementRepository,
                m -> m.getUser().getId().equals(user.getId()), "Not one of your measurements",
                () -> new BodyMeasurement(dto.id(), user),
                m -> m.update(type, NutritionSync.plausibleDay(dto.measuredOn()), dto.value()));
    }

    SyncItemResult upsertPhoto(User user, SyncPhoto dto) {
        return lww.upsert(PHOTO, user, dto.id(), dto.modifiedAt(), photoRepository,
                p -> p.getUser().getId().equals(user.getId()), "Not one of your photos",
                () -> new ProgressPhoto(dto.id(), user),
                p -> p.update(NutritionSync.plausibleDay(dto.takenOn()), Pose.fromDbValue(dto.pose())));
    }

    SyncItemResult delete(User user, SyncEntityType type, SyncDeletion dto) {
        return switch (type) {
            // The type's measurements go with it (ON DELETE CASCADE); clients drop them locally too.
            case MEASUREMENT_TYPE -> lww.delete(MEASUREMENT_TYPE, user, dto, typeRepository,
                    t -> t.isOwnedBy(user.getId()), "Not one of your measurement types");
            case MEASUREMENT -> lww.delete(MEASUREMENT, user, dto, measurementRepository,
                    m -> m.getUser().getId().equals(user.getId()), "Not one of your measurements");
            case PHOTO -> lww.delete(PHOTO, user, dto, photoRepository,
                    p -> p.getUser().getId().equals(user.getId()), "Not one of your photos",
                    p -> photoContent.deleteAfterCommit(user.getId(), p.getId()));
            default -> throw new IllegalStateException("Not a progress type: " + type);
        };
    }

    // ------------------------------------------------------------------ pull

    List<SyncMeasurementType> typesChangedSince(UUID userId, OffsetDateTime since) {
        return typeRepository.findVisibleChangedSince(userId, since).stream()
                .map(t -> new SyncMeasurementType(t.getId(), t.getName(), t.getUnit().toDbValue(), t.isCustom(),
                        t.getModifiedAt()))
                .toList();
    }

    List<SyncMeasurement> measurementsChangedSince(UUID userId, OffsetDateTime since) {
        return measurementRepository.findChangedSince(userId, since).stream()
                .map(m -> new SyncMeasurement(m.getId(), m.getType().getId(), m.getMeasuredOn(), m.getValue(),
                        m.getModifiedAt()))
                .toList();
    }

    List<SyncPhoto> photosChangedSince(UUID userId, OffsetDateTime since) {
        return photoRepository.findChangedSince(userId, since).stream()
                .map(p -> new SyncPhoto(p.getId(), p.getTakenOn(), p.getPose().toDbValue(), p.getModifiedAt(),
                        p.hasContent()))
                .toList();
    }
}
