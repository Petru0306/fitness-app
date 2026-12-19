package com.odyssey.fitnessapp.profile;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The onboarding answers, one per account: the entity's id is the user's id. Null / empty = not
 * answered. Areas to avoid (injuries) are deliberately not part of it; they stay on the phone.
 */
@Entity
@Table(name = "training_profiles")
public class TrainingProfile extends SyncableEntity {

    public enum Focus { STRENGTH, HYPERTROPHY, GENERAL, HYBRID }

    public enum Experience { BEGINNER, INTERMEDIATE, ADVANCED }

    public enum GymType { COMMERCIAL, HOME, CROSSFIT, BODYWEIGHT }

    /** Every answer, as replaced by one edit. */
    public record Answers(Focus focus, Experience experience, Integer daysPerWeek, Integer sessionMinutes,
                          GymType gymType, List<String> equipment, List<String> priorityMuscles, Boolean guided,
                          Sex sex, LocalDate birthDate, BigDecimal heightCm) {
    }

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Focus focus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Experience experience;

    @Column(name = "days_per_week")
    private Integer daysPerWeek;

    @Column(name = "session_minutes")
    private Integer sessionMinutes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "gym_type")
    private GymType gymType;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> equipment = List.of();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "priority_muscles", columnDefinition = "text[]", nullable = false)
    private List<String> priorityMuscles = List.of();

    private Boolean guided;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Sex sex;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "height_cm")
    private BigDecimal heightCm;

    protected TrainingProfile() {
    }

    public TrainingProfile(UUID userId) {
        super(userId);
    }

    public void update(Answers a) {
        this.focus = a.focus();
        this.experience = a.experience();
        this.daysPerWeek = a.daysPerWeek();
        this.sessionMinutes = a.sessionMinutes();
        this.gymType = a.gymType();
        this.equipment = a.equipment() == null ? List.of() : List.copyOf(a.equipment());
        this.priorityMuscles = a.priorityMuscles() == null ? List.of() : List.copyOf(a.priorityMuscles());
        this.guided = a.guided();
        this.sex = a.sex();
        this.birthDate = a.birthDate();
        this.heightCm = a.heightCm() == null ? null : a.heightCm().setScale(1, RoundingMode.HALF_UP);
        touch();
    }

    public Answers getAnswers() {
        return new Answers(focus, experience, daysPerWeek, sessionMinutes, gymType, equipment, priorityMuscles,
                guided, sex, birthDate, heightCm);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TrainingProfile other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
