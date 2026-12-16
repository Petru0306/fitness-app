package com.odyssey.fitnessapp.nutrition;

/**
 * The answer to a barcode scan. {@code status}: {@code found} ({@code food} is set),
 * {@code incomplete} (the product exists but without the values needed to log it; {@code name}
 * and {@code brand}, when known, help the user create it as their own food) or {@code not_found}.
 */
public record BarcodeLookupResponse(String status, FoodResponse food, String name, String brand) {

    static BarcodeLookupResponse found(Food food) {
        return new BarcodeLookupResponse("found", FoodResponse.from(food), null, null);
    }

    static BarcodeLookupResponse incomplete(String name, String brand) {
        return new BarcodeLookupResponse("incomplete", null, name, brand);
    }

    static BarcodeLookupResponse notFound() {
        return new BarcodeLookupResponse("not_found", null, null, null);
    }
}
