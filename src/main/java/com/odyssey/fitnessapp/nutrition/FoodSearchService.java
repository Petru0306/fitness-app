package com.odyssey.fitnessapp.nutrition;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Food search: the user's custom foods first, then Open Food Facts products. Deliberately not
 * transactional: no database connection is held while waiting for Open Food Facts.
 */
@Service
public class FoodSearchService {

    static final int MIN_QUERY_LENGTH = 2;
    static final int MAX_QUERY_LENGTH = 100;
    private static final int MAX_CUSTOM_RESULTS = 20;

    private static final Logger log = LoggerFactory.getLogger(FoodSearchService.class);

    private final FoodRepository foodRepository;
    private final OpenFoodFactsClient offClient;
    private final OffFoodCache offCache;

    public FoodSearchService(FoodRepository foodRepository, OpenFoodFactsClient offClient, OffFoodCache offCache) {
        this.foodRepository = foodRepository;
        this.offClient = offClient;
        this.offCache = offCache;
    }

    public FoodSearchResponse search(UUID userId, String rawQuery) {
        String query = normalize(rawQuery);
        String pattern = "%" + escapeLike(query) + "%";

        List<Food> foods = new ArrayList<>(foodRepository.searchCustom(userId, pattern, Limit.of(MAX_CUSTOM_RESULTS)));
        boolean complete = true;
        try {
            List<UUID> offIds = offCache.cachedResult(query).orElseGet(() -> {
                List<UUID> ids = offCache.store(offClient.search(query));
                offCache.rememberResult(query, ids);
                return ids;
            });
            foods.addAll(loadInOrder(offIds));
        } catch (OffUnavailableException e) {
            log.warn("Food search falls back to cached products: {}", e.getMessage());
            complete = false;
            foods.addAll(foodRepository.searchCachedOff(pattern, Limit.of(OpenFoodFactsClient.PAGE_SIZE)));
        }
        return new FoodSearchResponse(complete, foods.stream().map(FoodResponse::from).toList());
    }

    private List<Food> loadInOrder(List<UUID> ids) {
        Map<UUID, Food> byId = foodRepository.findAllByIdIn(ids).stream()
                .collect(Collectors.toMap(Food::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Trimmed, single-spaced, lower case: also the key of the result cache. */
    static String normalize(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (query.length() < MIN_QUERY_LENGTH || query.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException(
                    "Search text must be between " + MIN_QUERY_LENGTH + " and " + MAX_QUERY_LENGTH + " characters");
        }
        return query;
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
