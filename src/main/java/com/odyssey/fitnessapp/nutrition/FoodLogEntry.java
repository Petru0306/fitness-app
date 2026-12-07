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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * One food eaten in one meal of one day. The food's name and nutrients are copied in, so the
 * entry stays as logged even if the food is later edited or deleted ({@code food} becomes null).
 */
@Entity
@Table(name = "food_log_entries")
public class FoodLogEntry extends SyncableEntity {

    public static final BigDecimal MAX_QUANTITY_GRAMS = new BigDecimal("5000");
    /** Days before this are certainly a client bug (e.g. an unset date sent as epoch). */
    public static final LocalDate EARLIEST_DAY = LocalDate.of(2000, 1, 1);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "logged_on", nullable = false)
    private LocalDate loggedOn;

    @Column(nullable = false, length = 10)
    private Meal meal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id")
    private Food food;

    @Column(name = "food_name", nullable = false)
    private String foodName;

    @Column(name = "food_brand")
    private String foodBrand;

    @Column(name = "quantity_g", nullable = false)
    private BigDecimal quantityGrams;

    @Embedded
    private Nutrients nutrients;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected FoodLogEntry() {
    }

    public FoodLogEntry(UUID id, User user) {
        super(id);
        this.user = Objects.requireNonNull(user, "user");
    }

    public void update(LocalDate loggedOn, Meal meal, Food food, String foodName, String foodBrand,
                       BigDecimal quantityGrams, Nutrients nutrients) {
        this.loggedOn = Objects.requireNonNull(loggedOn, "loggedOn");
        this.meal = Objects.requireNonNull(meal, "meal");
        this.food = food;
        this.foodName = Food.requireText(foodName, "foodName", Food.NAME_MAX);
        this.foodBrand = Food.optionalText(foodBrand, Food.NAME_MAX);
        this.quantityGrams = quantity(quantityGrams);
        this.nutrients = Objects.requireNonNull(nutrients, "nutrients");
    }

    private static BigDecimal quantity(BigDecimal value) {
        Objects.requireNonNull(value, "quantityGrams");
        BigDecimal scaled = value.setScale(Nutrients.SCALE, RoundingMode.HALF_UP);
        if (scaled.signum() <= 0 || scaled.compareTo(MAX_QUANTITY_GRAMS) > 0) {
            throw new IllegalArgumentException("quantityGrams must be greater than 0 and at most " + MAX_QUANTITY_GRAMS);
        }
        return scaled;
    }

    public User getUser() {
        return user;
    }

    public LocalDate getLoggedOn() {
        return loggedOn;
    }

    public Meal getMeal() {
        return meal;
    }

    public Food getFood() {
        return food;
    }

    public String getFoodName() {
        return foodName;
    }

    public String getFoodBrand() {
        return foodBrand;
    }

    public BigDecimal getQuantityGrams() {
        return quantityGrams;
    }

    public Nutrients getNutrients() {
        return nutrients;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FoodLogEntry other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
