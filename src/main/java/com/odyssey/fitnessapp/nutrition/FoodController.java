package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Online-only food search. Custom foods and the food log are written through sync
 * ({@code /api/sync/push}); there is no REST CRUD for them, the mobile app being the only client.
 */
@RestController
@RequestMapping("/api/foods")
public class FoodController {

    private final FoodSearchService foodSearchService;
    private final BarcodeLookupService barcodeLookupService;

    public FoodController(FoodSearchService foodSearchService, BarcodeLookupService barcodeLookupService) {
        this.foodSearchService = foodSearchService;
        this.barcodeLookupService = barcodeLookupService;
    }

    @GetMapping("/search")
    public FoodSearchResponse search(@AuthenticationPrincipal UserPrincipal principal, @RequestParam("q") String query) {
        return foodSearchService.search(principal.getId(), query);
    }

    /** Online-only product lookup for the barcode scanner; 503 when Open Food Facts can't be reached. */
    @GetMapping("/barcode/{barcode}")
    public BarcodeLookupResponse barcode(@PathVariable("barcode") String barcode) {
        return barcodeLookupService.lookup(barcode);
    }
}
