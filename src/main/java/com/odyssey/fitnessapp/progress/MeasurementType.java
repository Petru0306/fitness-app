package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/** Predefined (no owner, English key as name) or a user's own kind of body measurement. */
@Entity
@Table(name = "measurement_types")
public class MeasurementType extends SyncableEntity {

    public static final int NAME_MAX = 100;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id", updatable = false)
    private User createdByUser;

    @Column(nullable = false, length = NAME_MAX)
    private String name;

    @Column(nullable = false, length = 10)
    private MeasurementUnit unit;

    protected MeasurementType() {
    }

    public static MeasurementType custom(UUID id, User owner, String name, MeasurementUnit unit) {
        MeasurementType type = new MeasurementType(id);
        type.createdByUser = Objects.requireNonNull(owner, "owner");
        type.update(name, unit);
        return type;
    }

    private MeasurementType(UUID id) {
        super(id);
    }

    public void update(String name, MeasurementUnit unit) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > NAME_MAX) {
            throw new IllegalArgumentException("name must be 1-" + NAME_MAX + " characters");
        }
        this.name = trimmed;
        this.unit = Objects.requireNonNull(unit, "unit");
    }

    public boolean isOwnedBy(UUID userId) {
        return createdByUser != null && createdByUser.getId().equals(userId);
    }

    public boolean isCustom() {
        return createdByUser != null;
    }

    public String getName() {
        return name;
    }

    public MeasurementUnit getUnit() {
        return unit;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MeasurementType other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
