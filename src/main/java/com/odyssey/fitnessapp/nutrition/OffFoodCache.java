package com.odyssey.fitnessapp.nutrition;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Open Food Facts products are stored in {@code foods} the first time a search returns them, so a
 * logged entry can point at a stable id, and searches still work (from the cache) when Open Food
 * Facts is down. Recent search results are remembered in memory, to spare the free API.
 */
@Component
public class OffFoodCache {

    static final Duration RESULT_TTL = Duration.ofHours(6);
    static final int MAX_CACHED_QUERIES = 1000;

    private static final String UPSERT = """
            INSERT INTO foods (id, source, barcode, name, brand, kcal_per_100g, protein_per_100g, carbs_per_100g,
                               fat_per_100g, serving_grams, serving_label)
            VALUES (?, 'off', ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (barcode) WHERE source = 'off' DO UPDATE SET
                name = EXCLUDED.name, brand = EXCLUDED.brand,
                kcal_per_100g = EXCLUDED.kcal_per_100g, protein_per_100g = EXCLUDED.protein_per_100g,
                carbs_per_100g = EXCLUDED.carbs_per_100g, fat_per_100g = EXCLUDED.fat_per_100g,
                serving_grams = EXCLUDED.serving_grams, serving_label = EXCLUDED.serving_label,
                modified_at = now(), updated_at = now()
            RETURNING id
            """;

    private record CachedResult(List<UUID> foodIds, Instant expiresAt) {
    }

    private final JdbcTemplate jdbc;
    private final Supplier<Instant> clock;
    private final Map<String, CachedResult> results = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CachedResult> eldest) {
            return size() > MAX_CACHED_QUERIES;
        }
    };

    @Autowired
    public OffFoodCache(JdbcTemplate jdbc) {
        this(jdbc, Instant::now);
    }

    OffFoodCache(JdbcTemplate jdbc, Supplier<Instant> clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Stores the products (insert or refresh by barcode) and returns their ids, in order. */
    @Transactional
    public List<UUID> store(List<OffProduct> products) {
        List<UUID> ids = new ArrayList<>(products.size());
        for (OffProduct p : products) {
            ids.add(jdbc.queryForObject(UPSERT, UUID.class, UUID.randomUUID(), p.barcode(), p.name(), p.brand(),
                    p.nutrients().kcal(), p.nutrients().protein(), p.nutrients().carbs(), p.nutrients().fat(),
                    p.servingGrams(), p.servingLabel()));
        }
        return ids;
    }

    public synchronized Optional<List<UUID>> cachedResult(String normalizedQuery) {
        CachedResult cached = results.get(normalizedQuery);
        if (cached == null) return Optional.empty();
        if (!clock.get().isBefore(cached.expiresAt())) {
            results.remove(normalizedQuery);
            return Optional.empty();
        }
        return Optional.of(cached.foodIds());
    }

    public synchronized void rememberResult(String normalizedQuery, List<UUID> foodIds) {
        results.put(normalizedQuery, new CachedResult(List.copyOf(foodIds), clock.get().plus(RESULT_TTL)));
    }
}
