package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** A body weight measurement on a calendar day, in kg (see V14 for why days are not unique). */
@Entity
@Table(name = "body_weight_entries")
public class BodyWeightEntry extends SyncableEntity {

    public static final BigDecimal MIN_KG = new BigDecimal("20");
    public static final BigDecimal MAX_KG = new BigDecimal("500");

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "measured_on", nullable = false)
    private LocalDate measuredOn;

    @Column(name = "weight_kg", nullable = false)
    private BigDecimal weightKg;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected BodyWeightEntry() {
    }

    public BodyWeightEntry(UUID id, User user) {
        super(id);
        this.user = Objects.requireNonNull(user, "user");
    }

    public void update(LocalDate measuredOn, BigDecimal weightKg) {
        Objects.requireNonNull(weightKg, "weightKg");
        BigDecimal scaled = weightKg.setScale(WeightUnit.STORAGE_SCALE, RoundingMode.HALF_UP);
        if (scaled.compareTo(MIN_KG) < 0 || scaled.compareTo(MAX_KG) > 0) {
            throw new IllegalArgumentException("weightKg must be between " + MIN_KG + " and " + MAX_KG);
        }
        this.measuredOn = Objects.requireNonNull(measuredOn, "measuredOn");
        this.weightKg = scaled;
    }

    public User getUser() {
        return user;
    }

    public LocalDate getMeasuredOn() {
        return measuredOn;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BodyWeightEntry other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
