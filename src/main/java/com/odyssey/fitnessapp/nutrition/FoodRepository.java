package com.odyssey.fitnessapp.nutrition;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodRepository extends JpaRepository<Food, UUID> {

    /** The user's custom foods written by the server after {@code since} (Open Food Facts products are never pulled). */
    @Query("SELECT f FROM Food f WHERE f.createdByUser.id = :userId AND f.updatedAt > :since")
    List<Food> findCustomChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);

    /** Foods a user may log from: any Open Food Facts product, or one of their own custom foods. */
    @Query("""
            SELECT f FROM Food f
            WHERE f.id = :id AND (f.source = com.odyssey.fitnessapp.nutrition.FoodSource.OFF OR f.createdByUser.id = :userId)
            """)
    Optional<Food> findUsable(@Param("id") UUID id, @Param("userId") UUID userId);

    /** Case-insensitive substring match; {@code pattern} must already be a LIKE pattern. */
    @Query("""
            SELECT f FROM Food f
            WHERE f.createdByUser.id = :userId AND LOWER(f.name) LIKE :pattern ESCAPE '\\'
            ORDER BY f.name
            """)
    List<Food> searchCustom(@Param("userId") UUID userId, @Param("pattern") String pattern, Limit limit);

    @Query("""
            SELECT f FROM Food f
            WHERE f.source = com.odyssey.fitnessapp.nutrition.FoodSource.OFF
              AND (LOWER(f.name) LIKE :pattern ESCAPE '\\' OR LOWER(f.brand) LIKE :pattern ESCAPE '\\')
            ORDER BY f.name
            """)
    List<Food> searchCachedOff(@Param("pattern") String pattern, Limit limit);

    List<Food> findAllByIdIn(Collection<UUID> ids);

    /** A cached Open Food Facts product with one of these barcodes. */
    @Query("""
            SELECT f FROM Food f
            WHERE f.source = com.odyssey.fitnessapp.nutrition.FoodSource.OFF AND f.barcode IN :barcodes
            ORDER BY f.barcode
            """)
    List<Food> findOffByBarcodeIn(@Param("barcodes") Collection<String> barcodes, Limit limit);
}
