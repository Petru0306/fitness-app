package com.odyssey.fitnessapp.nutrition;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class OffProductTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private Optional<OffProduct> parse(String productJson) {
        JsonNode node = json.readTree(productJson);
        return OffProduct.parse(node);
    }

    @Test
    void parsesASearchHit() {
        OffProduct product = parse("""
                {"code":"5941534003493","brands":["xx:Monor"],"serving_quantity":150.0,"serving_size":"1 pahar (150 g)",
                 "nutriments":{"energy-kcal_100g":129.0,"fat_100g":10.0,"carbohydrates_100g":3.4,"proteins_100g":6.3},
                 "product_name":"Greek yogurt","product_name_ro":"iaurt grecesc"}
                """).orElseThrow();

        assertThat(product.barcode()).isEqualTo("5941534003493");
        assertThat(product.name()).isEqualTo("iaurt grecesc");
        assertThat(product.brand()).isEqualTo("Monor");
        assertThat(product.nutrients().kcal()).isEqualByComparingTo("129");
        assertThat(product.nutrients().protein()).isEqualByComparingTo("6.3");
        assertThat(product.nutrients().carbs()).isEqualByComparingTo("3.4");
        assertThat(product.nutrients().fat()).isEqualByComparingTo("10");
        assertThat(product.servingGrams()).isEqualByComparingTo("150");
        assertThat(product.servingLabel()).isEqualTo("1 pahar (150 g)");
    }

    @Test
    void roundsFloatNoiseAndFallsBackToKilojoules() {
        OffProduct product = parse("""
                {"code":"123","brands":"Ferrero,Kinder","product_name":"Spread",
                 "nutriments":{"energy-kj_100g":2228,"fat_100g":30.89999999,"carbohydrates_100g":"57.5","proteins_100g":6.3}}
                """).orElseThrow();

        assertThat(product.brand()).isEqualTo("Ferrero");
        assertThat(product.nutrients().kcal()).isEqualByComparingTo("532.50"); // 2228 kJ / 4.184
        assertThat(product.nutrients().fat()).isEqualByComparingTo("30.90");
        assertThat(product.nutrients().carbs()).isEqualByComparingTo("57.5");
        assertThat(product.servingGrams()).isNull();
        assertThat(product.servingLabel()).isNull();
    }

    @Test
    void dropsProductsThatWouldMiscountTheDay() {
        // a macro missing
        assertThat(parse("""
                {"code":"1","product_name":"x","nutriments":{"energy-kcal_100g":100,"fat_100g":1,"proteins_100g":1}}
                """)).isEmpty();
        // no energy at all
        assertThat(parse("""
                {"code":"1","product_name":"x","nutriments":{"fat_100g":1,"carbohydrates_100g":1,"proteins_100g":1}}
                """)).isEmpty();
        // impossible: more than 100 g of macros per 100 g
        assertThat(parse("""
                {"code":"1","product_name":"x","nutriments":{"energy-kcal_100g":100,"fat_100g":60,"carbohydrates_100g":60,"proteins_100g":1}}
                """)).isEmpty();
        // negative value
        assertThat(parse("""
                {"code":"1","product_name":"x","nutriments":{"energy-kcal_100g":-5,"fat_100g":1,"carbohydrates_100g":1,"proteins_100g":1}}
                """)).isEmpty();
        // no name, or a barcode that isn't one
        assertThat(parse("""
                {"code":"1","product_name":" ","nutriments":{"energy-kcal_100g":100,"fat_100g":1,"carbohydrates_100g":1,"proteins_100g":1}}
                """)).isEmpty();
        assertThat(parse("""
                {"code":"abc","product_name":"x","nutriments":{"energy-kcal_100g":100,"fat_100g":1,"carbohydrates_100g":1,"proteins_100g":1}}
                """)).isEmpty();
    }

    @Test
    void ignoresAnImpossibleServing() {
        OffProduct product = parse("""
                {"code":"1","product_name":"x","serving_quantity":0,"serving_size":"0 g",
                 "nutriments":{"energy-kcal_100g":100,"fat_100g":1,"carbohydrates_100g":1,"proteins_100g":1}}
                """).orElseThrow();
        assertThat(product.servingGrams()).isNull();
        assertThat(product.servingLabel()).isNull();
    }
}
