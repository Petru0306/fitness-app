package com.odyssey.fitnessapp.exercise;

import java.util.List;

/**
 * How-to content of a library exercise, in REST responses and sync pulls (ignored in a push:
 * users cannot write it). Keys are English identifiers translated by the client; {@code mediaFrames} (start and end
 * position, shown alternately as an animation) and {@code mediaThumbnail} are paths under
 * {@code /api/exercise-media/}.
 */
public record ExerciseContentResponse(String equipment,
                                      String level,
                                      String category,
                                      String mechanic,
                                      String force,
                                      List<String> primaryMuscles,
                                      List<String> secondaryMuscles,
                                      List<String> instructions,
                                      List<String> mediaFrames,
                                      String mediaThumbnail) {

    /** Null for exercises without content (custom ones). */
    public static ExerciseContentResponse of(ExerciseContent content) {
        if (content == null || !content.isPresent()) {
            return null;
        }
        return new ExerciseContentResponse(content.getEquipment(), content.getLevel(), content.getCategory(),
                content.getMechanic(), content.getForce(), content.getPrimaryMuscles(),
                content.getSecondaryMuscles(), content.getInstructions(), content.getMediaFrames(),
                content.getMediaThumbnail());
    }
}
