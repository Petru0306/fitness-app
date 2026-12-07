package com.odyssey.fitnessapp.nutrition;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface BodyWeightEntryRepository extends JpaRepository<BodyWeightEntry, UUID> {

    @Query("SELECT e FROM BodyWeightEntry e WHERE e.user.id = :userId AND e.updatedAt > :since")
    List<BodyWeightEntry> findChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);
}
