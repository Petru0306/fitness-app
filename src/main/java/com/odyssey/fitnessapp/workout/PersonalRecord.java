package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "personal_records")
public class PersonalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @NotNull
    @Column(name = "record_type", nullable = false, length = 20)
    private RecordType recordType;

    @NotNull
    @Column(nullable = false, precision = 11, scale = 3)
    private BigDecimal value;

    @NotNull
    @Column(name = "achieved_at", nullable = false)
    private OffsetDateTime achievedAt;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "achieved_in_workout_set_id", nullable = false)
    private WorkoutSet achievedInSet;

    protected PersonalRecord() {
    }

    public PersonalRecord(User user, Exercise exercise, RecordType recordType, BigDecimal value,
                           OffsetDateTime achievedAt, WorkoutSet achievedInSet) {
        this.user = user;
        this.exercise = exercise;
        this.recordType = recordType;
        this.value = value;
        this.achievedAt = achievedAt;
        this.achievedInSet = achievedInSet;
    }

    public void update(BigDecimal value, OffsetDateTime achievedAt, WorkoutSet achievedInSet) {
        this.value = value;
        this.achievedAt = achievedAt;
        this.achievedInSet = achievedInSet;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Exercise getExercise() {
        return exercise;
    }

    public RecordType getRecordType() {
        return recordType;
    }

    public BigDecimal getValue() {
        return value;
    }

    public OffsetDateTime getAchievedAt() {
        return achievedAt;
    }

    public WorkoutSet getAchievedInSet() {
        return achievedInSet;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PersonalRecord other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
