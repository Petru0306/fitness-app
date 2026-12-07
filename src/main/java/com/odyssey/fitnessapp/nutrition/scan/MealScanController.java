package com.odyssey.fitnessapp.nutrition.scan;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;

/**
 * AI meal scan: POST a JPEG, get estimated foods back (nothing is logged). 429 when today's
 * allowance is used up, 503 when the server has no model configured or the model fails
 * (a failed scan doesn't count against the allowance).
 */
@RestController
@RequestMapping("/api/meals/scan")
public class MealScanController {

    private final MealScanService service;

    public MealScanController(MealScanService service) {
        this.service = service;
    }

    @GetMapping
    public MealScanStatus status(@AuthenticationPrincipal UserPrincipal principal) {
        return service.status(principal.getId());
    }

    @PostMapping(consumes = MediaType.IMAGE_JPEG_VALUE)
    public MealScanResponse scan(@AuthenticationPrincipal UserPrincipal principal, InputStream body) {
        return service.scan(principal.getId(), body);
    }
}
