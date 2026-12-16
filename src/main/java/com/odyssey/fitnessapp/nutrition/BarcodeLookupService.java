package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.common.ServiceUnavailableException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Barcode → product, for the phone's barcode scanner. A product already in {@code foods} is
 * answered from there; otherwise Open Food Facts is asked and a usable product is stored like
 * a search result, so it gets a stable id the food log can point at. Not transactional: no
 * database connection is held while waiting for Open Food Facts.
 */
@Service
public class BarcodeLookupService {

    /** EAN-8, UPC-A (12), EAN-13, GTIN-14. */
    private static final Pattern BARCODE = Pattern.compile("\\d{8}|\\d{12,14}");

    private final FoodRepository foodRepository;
    private final OpenFoodFactsClient offClient;
    private final OffFoodCache offCache;

    public BarcodeLookupService(FoodRepository foodRepository, OpenFoodFactsClient offClient, OffFoodCache offCache) {
        this.foodRepository = foodRepository;
        this.offClient = offClient;
        this.offCache = offCache;
    }

    public BarcodeLookupResponse lookup(String rawBarcode) {
        String barcode = rawBarcode == null ? "" : rawBarcode.strip();
        if (!BARCODE.matcher(barcode).matches()) {
            throw new IllegalArgumentException("A barcode is 8, 12, 13 or 14 digits");
        }
        List<Food> cached = foodRepository.findOffByBarcodeIn(variants(barcode), Limit.of(1));
        if (!cached.isEmpty()) return BarcodeLookupResponse.found(cached.getFirst());

        OpenFoodFactsClient.ProductLookup lookup;
        try {
            lookup = offClient.product(barcode);
        } catch (OffUnavailableException e) {
            throw new ServiceUnavailableException("Product lookup is unavailable, try again later");
        }
        return switch (lookup) {
            case OpenFoodFactsClient.ProductLookup.Found found -> {
                UUID id = offCache.store(List.of(found.product())).getFirst();
                yield foodRepository.findById(id)
                        .map(BarcodeLookupResponse::found)
                        .orElseThrow(() -> new IllegalStateException("Stored product " + id + " is missing"));
            }
            case OpenFoodFactsClient.ProductLookup.Incomplete incomplete ->
                    BarcodeLookupResponse.incomplete(incomplete.name(), incomplete.brand());
            case OpenFoodFactsClient.ProductLookup.NotFound ignored -> BarcodeLookupResponse.notFound();
        };
    }

    /**
     * The same product can be stored under its UPC-A (12 digits, what scanners read) or as the
     * EAN-13 with a leading zero (how Open Food Facts often keeps it).
     */
    static Set<String> variants(String barcode) {
        Set<String> codes = new LinkedHashSet<>();
        codes.add(barcode);
        if (barcode.length() == 12) codes.add("0" + barcode);
        if (barcode.length() == 13 && barcode.startsWith("0")) codes.add(barcode.substring(1));
        return codes;
    }
}
