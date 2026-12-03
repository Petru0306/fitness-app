package com.odyssey.fitnessapp.user;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class WeightUnitTest {

    @ParameterizedTest
    @ValueSource(strings = {"0", "2.5", "45", "135", "225", "225.5", "315.25", "1000", "1999.99", "0.01"})
    void lbsValueSurvivesKgStorageRoundTrip(String lbs) {
        BigDecimal entered = new BigDecimal(lbs);
        BigDecimal storedKg = WeightUnit.LBS.toKg(entered);

        assertThat(storedKg.scale()).isEqualTo(WeightUnit.STORAGE_SCALE);
        assertThat(WeightUnit.LBS.fromKg(storedKg)).isEqualByComparingTo(entered);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "2.5", "102.25", "1999.99"})
    void kgValueIsStoredUnchanged(String kg) {
        BigDecimal entered = new BigDecimal(kg);

        assertThat(WeightUnit.KG.toKg(entered)).isEqualByComparingTo(entered);
        assertThat(WeightUnit.KG.fromKg(WeightUnit.KG.toKg(entered))).isEqualByComparingTo(entered);
    }

    @Test
    void convertsUsingExactPoundDefinition() {
        assertThat(WeightUnit.LBS.toKg(new BigDecimal("100"))).isEqualByComparingTo("45.359");
        assertThat(WeightUnit.LBS.fromKg(new BigDecimal("100"))).isEqualByComparingTo("220.46");
    }
}
