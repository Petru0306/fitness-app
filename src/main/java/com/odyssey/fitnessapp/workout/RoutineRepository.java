package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoutineRepository extends JpaRepository<Routine, UUID> {

    Optional<Routine> findByIdAndUserId(UUID id, UUID userId);

    List<Routine> findAllByUserId(UUID userId);
}
