package com.odyssey.fitnessapp.nutrition;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * An Open Food Facts product with everything needed to log it. Products missing energy or any
 * macro, or with impossible values, are dropped: logging them would silently under-count the day.
 */
record OffProduct(String barcode, String name, String brand, Nutrients nutrients,
                  BigDecimal servingGrams, String servingLabel) {

    private static final Pattern BARCODE = Pattern.compile("\\d{1,32}");
    /** Search returns brands as taxonomy tags ("xx:Monor"); the product API as "Ferrero,Kinder". */
    private static final Pattern TAXONOMY_PREFIX = Pattern.compile("^[a-z]{2}:");
    private static final BigDecimal KJ_PER_KCAL = new BigDecimal("4.184");
    /** Protein + carbs + fat can't exceed 100 g per 100 g; a little slack for label rounding. */
    private static final BigDecimal MAX_MACRO_SUM = new BigDecimal("105");

    static Optional<OffProduct> parse(JsonNode product) {
        String barcode = product.path("code").asString("").strip();
        if (!BARCODE.matcher(barcode).matches()) return Optional.empty();

        String name = firstText(product, "product_name_ro", "product_name", "product_name_en");
        if (name == null) return Optional.empty();

        JsonNode n = product.path("nutriments");
        BigDecimal kcal = number(n.path("energy-kcal_100g"));
        if (kcal == null) {
            BigDecimal kj = number(n.path("energy-kj_100g"));
            kcal = kj == null ? null : kj.divide(KJ_PER_KCAL, Nutrients.SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal protein = number(n.path("proteins_100g"));
        BigDecimal carbs = number(n.path("carbohydrates_100g"));
        BigDecimal fat = number(n.path("fat_100g"));
        if (kcal == null || protein == null || carbs == null || fat == null) return Optional.empty();
        if (protein.add(carbs).add(fat).compareTo(MAX_MACRO_SUM) > 0) return Optional.empty();

        Nutrients nutrients;
        try {
            nutrients = new Nutrients(kcal, protein, carbs, fat);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        BigDecimal servingGrams = number(product.path("serving_quantity"));
        String servingLabel = null;
        if (servingGrams != null) {
            servingGrams = servingGrams.setScale(Nutrients.SCALE, RoundingMode.HALF_UP);
            if (servingGrams.signum() <= 0 || servingGrams.compareTo(Food.MAX_SERVING_GRAMS) > 0) {
                servingGrams = null;
            } else {
                servingLabel = truncate(product.path("serving_size").asString("").strip(), Food.SERVING_LABEL_MAX);
            }
        }
        return Optional.of(new OffProduct(barcode, truncate(name, Food.NAME_MAX), brand(product.path("brands")),
                nutrients, servingGrams, servingLabel));
    }

    /** The product's name, as {@link #parse} would take it; null when it has none. */
    static String nameOf(JsonNode product) {
        return truncate(firstText(product, "product_name_ro", "product_name", "product_name_en"), Food.NAME_MAX);
    }

    static String brandOf(JsonNode product) {
        return brand(product.path("brands"));
    }

    private static String firstText(JsonNode product, String... fields) {
        for (String field : fields) {
            String value = product.path(field).asString("").strip();
            if (!value.isEmpty()) return value;
        }
        return null;
    }

    private static String brand(JsonNode brands) {
        String first = brands.isArray()
                ? (brands.isEmpty() ? "" : brands.path(0).asString(""))
                : brands.asString("").split(",")[0];
        String brand = TAXONOMY_PREFIX.matcher(first.strip()).replaceFirst("").strip();
        return brand.isEmpty() ? null : truncate(brand, Food.NAME_MAX);
    }

    private static BigDecimal number(JsonNode node) {
        BigDecimal value = null;
        if (node.isNumber()) {
            value = node.decimalValue();
        } else if (node.isString()) {
            try {
                value = new BigDecimal(node.asString().strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return value == null || value.signum() < 0 ? null : value;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.isEmpty()) return null;
        return value.length() <= max ? value : value.substring(0, max).strip();
    }
}
