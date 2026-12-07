package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** One measurement on a day: cm for lengths, % for body fat (4 decimals, see V15). */
@Entity
@Table(name = "body_measurements")
public class BodyMeasurement extends SyncableEntity {

    public static final int SCALE = 4;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_id", nullable = false)
    private MeasurementType type;

    @Column(name = "measured_on", nullable = false)
    private LocalDate measuredOn;

    @Column(nullable = false)
    private BigDecimal value;

    protected BodyMeasurement() {
    }

    public BodyMeasurement(UUID id, User user) {
        super(id);
        this.user = Objects.requireNonNull(user, "user");
    }

    public void update(MeasurementType type, LocalDate measuredOn, BigDecimal value) {
        Objects.requireNonNull(type, "type");
        BigDecimal scaled = Objects.requireNonNull(value, "value").setScale(SCALE, RoundingMode.HALF_UP);
        if (!type.getUnit().accepts(scaled)) {
            throw new IllegalArgumentException("value must be between " + type.getUnit().min() + " and "
                    + type.getUnit().max() + " for a " + type.getUnit().toDbValue() + " measurement");
        }
        this.type = type;
        this.measuredOn = Objects.requireNonNull(measuredOn, "measuredOn");
        this.value = scaled;
    }

    public User getUser() {
        return user;
    }

    public MeasurementType getType() {
        return type;
    }

    public LocalDate getMeasuredOn() {
        return measuredOn;
    }

    public BigDecimal getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BodyMeasurement other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
