package com.odyssey.fitnessapp.nutrition;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Energy and macros per 100 g (per 100 ml for drinks), 2 decimals. Embedded in a food and copied
 * into each log entry, so a logged day never changes when its food does.
 */
@Embeddable
public class Nutrients {

    public static final int SCALE = 2;
    public static final BigDecimal MAX_KCAL = new BigDecimal("1000");
    public static final BigDecimal MAX_GRAMS = new BigDecimal("100");

    @Column(name = "kcal_per_100g", nullable = false)
    private BigDecimal kcal;

    @Column(name = "protein_per_100g", nullable = false)
    private BigDecimal protein;

    @Column(name = "carbs_per_100g", nullable = false)
    private BigDecimal carbs;

    @Column(name = "fat_per_100g", nullable = false)
    private BigDecimal fat;

    protected Nutrients() {
    }

    public Nutrients(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
        this.kcal = checked(kcal, MAX_KCAL, "kcal");
        this.protein = checked(protein, MAX_GRAMS, "protein");
        this.carbs = checked(carbs, MAX_GRAMS, "carbs");
        this.fat = checked(fat, MAX_GRAMS, "fat");
    }

    private static BigDecimal checked(BigDecimal value, BigDecimal max, String name) {
        Objects.requireNonNull(value, name);
        BigDecimal scaled = value.setScale(SCALE, RoundingMode.HALF_UP);
        if (scaled.signum() < 0 || scaled.compareTo(max) > 0) {
            throw new IllegalArgumentException(name + " per 100 g must be between 0 and " + max);
        }
        return scaled;
    }

    public BigDecimal kcal() {
        return kcal;
    }

    public BigDecimal protein() {
        return protein;
    }

    public BigDecimal carbs() {
        return carbs;
    }

    public BigDecimal fat() {
        return fat;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Nutrients other)) return false;
        return kcal.compareTo(other.kcal) == 0 && protein.compareTo(other.protein) == 0
                && carbs.compareTo(other.carbs) == 0 && fat.compareTo(other.fat) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kcal.stripTrailingZeros(), protein.stripTrailingZeros(), carbs.stripTrailingZeros(),
                fat.stripTrailingZeros());
    }
}
