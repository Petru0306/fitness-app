package com.odyssey.fitnessapp.nutrition.scan;

import java.time.Instant;

/** Whether scanning is available and how many scans are left today (the count resets at {@code resetsAt}). */
public record MealScanStatus(boolean enabled, int dailyLimit, int remainingToday, Instant resetsAt) {
}
