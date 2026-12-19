package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface SplitRepository extends JpaRepository<Split, UUID> {

    List<Split> findAllByUserId(UUID userId);

    List<Split> findAllByUserIdAndUpdatedAtAfter(UUID userId, OffsetDateTime since);
}
