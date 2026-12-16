package com.odyssey.fitnessapp.nutrition.scan;

import com.odyssey.fitnessapp.common.Jpeg;
import com.odyssey.fitnessapp.common.PayloadTooLargeException;
import com.odyssey.fitnessapp.common.ServiceUnavailableException;
import com.odyssey.fitnessapp.common.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Meal photo and/or description → estimated foods. Online only, limited per account per day (a
 * description counts like a photo); both are forwarded to the model and not stored. Nothing is logged here: the phone shows the estimates,
 * the user corrects them, and the chosen ones become ordinary food log entries through sync.
 */
@Service
public class MealScanService {

    static final int MAX_FOODS = 20;
    static final int MAX_NAME_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 1000;
    // Food log limits (V14): grams in (0, 5000], kcal in [0, 1000], macros in [0, 100] per 100 g.
    private static final BigDecimal MAX_GRAMS = new BigDecimal("5000");
    private static final BigDecimal MAX_KCAL = new BigDecimal("1000");
    private static final BigDecimal MAX_MACRO = new BigDecimal("100");

    private final MealVision vision;
    private final MealScanQuota quota;
    private final int dailyLimit;
    private final int maxBytes;

    public MealScanService(MealVision vision, MealScanQuota quota,
                           @Value("${app.meal-scan.daily-limit}") int dailyLimit,
                           @Value("${app.meal-scan.max-bytes}") int maxBytes) {
        this.vision = vision;
        this.quota = quota;
        this.dailyLimit = dailyLimit;
        this.maxBytes = maxBytes;
    }

    public MealScanStatus status(UUID userId) {
        boolean enabled = vision.isConfigured() && dailyLimit > 0;
        int remaining = enabled ? Math.max(0, dailyLimit - quota.used(userId)) : 0;
        return new MealScanStatus(enabled, enabled ? dailyLimit : 0, remaining,
                quota.today().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    /** A photo alone (the original endpoint, still used by older app builds). */
    public MealScanResponse scan(UUID userId, InputStream body) {
        return estimate(userId, body, null);
    }

    /**
     * Estimates from a photo ({@code photo} may be null), a description (may be null or blank),
     * or both; at least one is required.
     */
    public MealScanResponse estimate(UUID userId, InputStream photo, String description) {
        if (!vision.isConfigured() || dailyLimit <= 0) {
            throw new ServiceUnavailableException("Meal scan is not available on this server");
        }
        // Read and check the input before spending an allowance on it.
        byte[] jpeg = null;
        if (photo != null) {
            jpeg = readAtMost(photo, maxBytes);
            if (!Jpeg.looksLikeJpeg(jpeg)) {
                throw new IllegalArgumentException("Content must be a JPEG image");
            }
        }
        String text = description == null || description.isBlank() ? null : description.strip();
        if (text != null && text.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("A meal description can be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        MealInput input = new MealInput(jpeg, text);
        LocalDate day = quota.today();
        if (!quota.tryReserve(userId, dailyLimit)) {
            throw new TooManyRequestsException("Daily meal scan limit reached (" + dailyLimit + ")");
        }
        ScannedMeal meal;
        try {
            meal = vision.estimate(input);
        } catch (MealVisionUnavailableException e) {
            quota.release(userId, day);
            throw new ServiceUnavailableException("Meal scan is temporarily unavailable, try again later");
        } catch (RuntimeException e) {
            quota.release(userId, day);
            throw e;
        }
        return new MealScanResponse(clean(meal), cleanNote(meal.note()), Math.max(0, dailyLimit - quota.used(userId)));
    }

    /** Keeps what the food log accepts: named items with a positive weight, values clamped and rounded to 2 decimals. */
    static List<MealScanResponse.Food> clean(ScannedMeal meal) {
        List<MealScanResponse.Food> foods = new ArrayList<>();
        if (meal == null || meal.foods() == null) return foods;
        for (ScannedMeal.Item item : meal.foods()) {
            if (foods.size() == MAX_FOODS) break;
            if (item == null || item.name() == null || item.name().isBlank()) continue;
            BigDecimal grams = clamp(item.grams(), MAX_GRAMS);
            if (grams == null || grams.signum() <= 0) continue;
            BigDecimal kcal = clamp(item.kcalPer100g(), MAX_KCAL);
            BigDecimal protein = clamp(item.proteinPer100g(), MAX_MACRO);
            BigDecimal carbs = clamp(item.carbsPer100g(), MAX_MACRO);
            BigDecimal fat = clamp(item.fatPer100g(), MAX_MACRO);
            if (kcal == null || protein == null || carbs == null || fat == null) continue;
            String name = item.name().strip();
            if (name.length() > MAX_NAME_LENGTH) name = name.substring(0, MAX_NAME_LENGTH).strip();
            foods.add(new MealScanResponse.Food(name, grams, kcal, protein, carbs, fat));
        }
        return foods;
    }

    private static String cleanNote(String note) {
        if (note == null || note.isBlank()) return null;
        String n = note.strip();
        return n.length() > 500 ? n.substring(0, 500) : n;
    }

    /** Rounded to 2 decimals and clamped to [0, max]; null when not a finite number. */
    private static BigDecimal clamp(double value, BigDecimal max) {
        if (!Double.isFinite(value)) return null;
        BigDecimal v = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
        if (v.signum() < 0) return BigDecimal.ZERO.setScale(2);
        return v.compareTo(max) > 0 ? max.setScale(2) : v;
    }

    private static byte[] readAtMost(InputStream body, int maxBytes) {
        try {
            byte[] content = body.readNBytes(maxBytes + 1);
            if (content.length > maxBytes) {
                throw new PayloadTooLargeException("A meal photo can be at most " + (maxBytes / (1024 * 1024)) + " MB");
            }
            return content;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
