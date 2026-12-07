package com.odyssey.fitnessapp.progress;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgressPhotoRepository extends JpaRepository<ProgressPhoto, UUID> {

    @Query("SELECT p FROM ProgressPhoto p WHERE p.user.id = :userId AND p.updatedAt > :since")
    List<ProgressPhoto> findChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);

    Optional<ProgressPhoto> findByIdAndUserId(UUID id, UUID userId);
}
