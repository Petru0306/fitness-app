package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * A food a meal can be logged from. Open Food Facts products are written by
 * {@link OffFoodCache} (native upsert by barcode); this entity is how custom foods are created
 * and edited, and how both kinds are read.
 */
@Entity
@Table(name = "foods")
public class Food extends SyncableEntity {

    public static final int NAME_MAX = 255;
    public static final int SERVING_LABEL_MAX = 100;
    public static final BigDecimal MAX_SERVING_GRAMS = new BigDecimal("5000");

    @Column(nullable = false, updatable = false, length = 10)
    private FoodSource source;

    @Column(updatable = false, length = 32)
    private String barcode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id", updatable = false)
    private User createdByUser;

    @Column(nullable = false)
    private String name;

    private String brand;

    @Embedded
    private Nutrients nutrients;

    @Column(name = "serving_grams")
    private BigDecimal servingGrams;

    @Column(name = "serving_label", length = SERVING_LABEL_MAX)
    private String servingLabel;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Food() {
    }

    /** A custom food owned by {@code owner}. */
    public static Food custom(UUID id, User owner, String name, String brand, Nutrients nutrients,
                              BigDecimal servingGrams, String servingLabel) {
        Food food = new Food(id);
        food.source = FoodSource.CUSTOM;
        food.createdByUser = Objects.requireNonNull(owner, "owner");
        food.update(name, brand, nutrients, servingGrams, servingLabel);
        return food;
    }

    private Food(UUID id) {
        super(id);
    }

    public void update(String name, String brand, Nutrients nutrients, BigDecimal servingGrams, String servingLabel) {
        this.name = requireText(name, "name", NAME_MAX);
        this.brand = optionalText(brand, NAME_MAX);
        this.nutrients = Objects.requireNonNull(nutrients, "nutrients");
        this.servingGrams = servingGrams(servingGrams);
        this.servingLabel = this.servingGrams == null ? null : optionalText(servingLabel, SERVING_LABEL_MAX);
    }

    static String requireText(String value, String field, int max) {
        String trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(field + " must be at most " + max + " characters");
        }
        return trimmed;
    }

    static String optionalText(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.strip();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException("text must be at most " + max + " characters");
        }
        return trimmed;
    }

    private static BigDecimal servingGrams(BigDecimal value) {
        if (value == null) return null;
        BigDecimal scaled = value.setScale(Nutrients.SCALE, RoundingMode.HALF_UP);
        if (scaled.signum() <= 0 || scaled.compareTo(MAX_SERVING_GRAMS) > 0) {
            throw new IllegalArgumentException("servingGrams must be greater than 0 and at most " + MAX_SERVING_GRAMS);
        }
        return scaled;
    }

    public boolean isOwnedBy(UUID userId) {
        return createdByUser != null && createdByUser.getId().equals(userId);
    }

    public FoodSource getSource() {
        return source;
    }

    public String getBarcode() {
        return barcode;
    }

    public User getCreatedByUser() {
        return createdByUser;
    }

    public String getName() {
        return name;
    }

    public String getBrand() {
        return brand;
    }

    public Nutrients getNutrients() {
        return nutrients;
    }

    public BigDecimal getServingGrams() {
        return servingGrams;
    }

    public String getServingLabel() {
        return servingLabel;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Food other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
