package com.odyssey.fitnessapp.exercise;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

/**
 * How-to content of a library exercise: what it works, what it needs, the steps and the photos of
 * its start and end positions. Curated reference data written only by migrations (V19), so it is
 * read-only here: custom exercises have none, and JPA never writes these columns (the database
 * defaults apply on insert).
 *
 * <p>Keys ({@code equipment}, {@code level}, muscles...) are English identifiers the phone
 * translates. Media paths are relative to the exercise media directory, served at
 * {@code /api/exercise-media/{path}}.
 */
@Embeddable
public class ExerciseContent {

    @Column(name = "source", insertable = false, updatable = false)
    private String source;

    @Column(name = "external_id", insertable = false, updatable = false)
    private String externalId;

    @Column(name = "equipment", insertable = false, updatable = false)
    private String equipment;

    @Column(name = "level", insertable = false, updatable = false)
    private String level;

    @Column(name = "category", insertable = false, updatable = false)
    private String category;

    @Column(name = "mechanic", insertable = false, updatable = false)
    private String mechanic;

    @Column(name = "force_type", insertable = false, updatable = false)
    private String force;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "primary_muscles", columnDefinition = "text[]", insertable = false, updatable = false)
    private List<String> primaryMuscles;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "secondary_muscles", columnDefinition = "text[]", insertable = false, updatable = false)
    private List<String> secondaryMuscles;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "instructions", columnDefinition = "text[]", insertable = false, updatable = false)
    private List<String> instructions;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "media_frames", columnDefinition = "text[]", insertable = false, updatable = false)
    private List<String> mediaFrames;

    @Column(name = "media_thumbnail", insertable = false, updatable = false)
    private String mediaThumbnail;

    protected ExerciseContent() {
    }

    /** Whether there is anything to show: custom exercises (and a fresh insert before reload) have nothing. */
    public boolean isPresent() {
        return source != null;
    }

    public String getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getEquipment() {
        return equipment;
    }

    public String getLevel() {
        return level;
    }

    public String getCategory() {
        return category;
    }

    public String getMechanic() {
        return mechanic;
    }

    public String getForce() {
        return force;
    }

    public List<String> getPrimaryMuscles() {
        return orEmpty(primaryMuscles);
    }

    public List<String> getSecondaryMuscles() {
        return orEmpty(secondaryMuscles);
    }

    public List<String> getInstructions() {
        return orEmpty(instructions);
    }

    public List<String> getMediaFrames() {
        return orEmpty(mediaFrames);
    }

    public String getMediaThumbnail() {
        return mediaThumbnail;
    }

    private static List<String> orEmpty(List<String> list) {
        return list == null ? List.of() : List.copyOf(list);
    }
}
