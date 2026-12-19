package com.odyssey.fitnessapp.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TrainingProfileRepository extends JpaRepository<TrainingProfile, UUID> {
}
