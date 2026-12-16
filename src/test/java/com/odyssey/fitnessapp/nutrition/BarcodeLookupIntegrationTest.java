package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.common.ServiceUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class BarcodeLookupIntegrationTest {

    @MockitoBean private OpenFoodFactsClient offClient;
    @Autowired private BarcodeLookupService service;
    @Autowired private JdbcTemplate jdbc;

    /** 11 random digits after "9": unique per run, and a valid UPC-A length once a digit is added. */
    private final String prefix = "9" + String.format("%010d", ThreadLocalRandom.current().nextLong(10_000_000_000L));

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM foods WHERE source = 'off' AND (barcode LIKE ? OR barcode LIKE ?)", prefix + "%", "0" + prefix + "%");
    }

    @Test
    void aFoundProductIsStoredAndLaterAnsweredFromTheDatabase() {
        String code = prefix + "12";
        when(offClient.product(code)).thenReturn(new OpenFoodFactsClient.ProductLookup.Found(product(code, "Iaurt grecesc")));

        BarcodeLookupResponse first = service.lookup(" " + code + " ");
        assertThat(first.status()).isEqualTo("found");
        assertThat(first.food().name()).isEqualTo("Iaurt grecesc");
        assertThat(first.food().barcode()).isEqualTo(code);
        assertThat(first.food().source()).isEqualTo("off");

        BarcodeLookupResponse second = service.lookup(code);
        assertThat(second.food().id()).isEqualTo(first.food().id());
        verify(offClient, times(1)).product(anyString());
    }

    @Test
    void aUpcAFindsTheSameProductStoredAsEan13() {
        String upc = prefix + "3";
        String ean = "0" + upc;
        when(offClient.product(ean)).thenReturn(new OpenFoodFactsClient.ProductLookup.Found(product(ean, "Cereale")));
        BarcodeLookupResponse stored = service.lookup(ean);

        BarcodeLookupResponse viaUpc = service.lookup(upc);
        assertThat(viaUpc.food().id()).isEqualTo(stored.food().id());
        verify(offClient, never()).product(upc);
    }

    @Test
    void incompleteAndUnknownProductsAreReportedAndNotStored() {
        String incomplete = prefix + "45";
        String unknown = prefix + "46";
        when(offClient.product(incomplete)).thenReturn(new OpenFoodFactsClient.ProductLookup.Incomplete("Napolitane", "Joe"));
        when(offClient.product(unknown)).thenReturn(new OpenFoodFactsClient.ProductLookup.NotFound());

        assertThat(service.lookup(incomplete)).isEqualTo(BarcodeLookupResponse.incomplete("Napolitane", "Joe"));
        assertThat(service.lookup(unknown)).isEqualTo(BarcodeLookupResponse.notFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM foods WHERE barcode LIKE ?", Integer.class, prefix + "%")).isZero();
    }

    @Test
    void openFoodFactsDownIsUnavailableAndBadCodesAreRejectedWithoutAsking() {
        when(offClient.product(anyString())).thenThrow(new OffUnavailableException("down"));
        assertThatThrownBy(() -> service.lookup(prefix + "78")).isInstanceOf(ServiceUnavailableException.class);

        for (String bad : new String[]{"", "1234567", "123456789", "12345678901", "123456789012345", "12345678901a", "../12345678"}) {
            assertThatThrownBy(() -> service.lookup(bad)).as(bad).isInstanceOf(IllegalArgumentException.class);
        }
        verify(offClient, times(1)).product(anyString());
    }

    private static OffProduct product(String barcode, String name) {
        return new OffProduct(barcode, name, "Marca",
                new Nutrients(new BigDecimal("97"), new BigDecimal("9"), new BigDecimal("3.5"), new BigDecimal("5")),
                new BigDecimal("150"), "1 pahar (150 g)");
    }
}
