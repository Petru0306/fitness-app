package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;
import com.odyssey.fitnessapp.profile.TrainingProfile;
import com.odyssey.fitnessapp.profile.TrainingProfile.Experience;
import com.odyssey.fitnessapp.profile.TrainingProfile.Focus;
import com.odyssey.fitnessapp.profile.TrainingProfile.GymType;
import com.odyssey.fitnessapp.profile.TrainingProfileRepository;
import com.odyssey.fitnessapp.user.User;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Function;

import static com.odyssey.fitnessapp.sync.SyncEntityType.TRAINING_PROFILE;

/** Push and pull of the onboarding answers: one entity per account, never deleted on its own. */
@Component
class TrainingProfileSync {

    /** Same limits as the targets questionnaire, with a day of slack for time zones. */
    private static final int MIN_AGE = 14;
    private static final int MAX_AGE = 100;

    private final TrainingProfileRepository repository;
    private final LastWriteWins lww;

    TrainingProfileSync(TrainingProfileRepository repository, LastWriteWins lww) {
        this.repository = repository;
        this.lww = lww;
    }

    SyncItemResult upsert(User user, SyncTrainingProfile dto) {
        // The id is the owner: checked before any lookup, so another account's profile is never touched.
        if (!dto.id().equals(user.getId())) {
            return SyncItemResult.rejected(TRAINING_PROFILE, dto.id(), "Not your profile");
        }
        LocalDate today = LocalDate.now();
        if (dto.birthDate() != null && (dto.birthDate().isAfter(today.minusYears(MIN_AGE).plusDays(1))
                || dto.birthDate().isBefore(today.minusYears(MAX_AGE + 1)))) {
            throw new IllegalArgumentException("birthDate is out of range");
        }
        TrainingProfile.Answers answers = new TrainingProfile.Answers(
                parse(dto.focus(), Focus::valueOf), parse(dto.experience(), Experience::valueOf),
                dto.daysPerWeek(), dto.sessionMinutes(), parse(dto.gymType(), GymType::valueOf),
                dto.equipment(), dto.priorityMuscles(), dto.guided(), parse(dto.sex(), Sex::valueOf),
                dto.birthDate(), dto.heightCm());
        return lww.upsert(TRAINING_PROFILE, user, dto.id(), dto.modifiedAt(), repository,
                profile -> true, "", () -> new TrainingProfile(user.getId()), profile -> profile.update(answers));
    }

    /** Always the whole profile (it is tiny); null until the questionnaire is first saved. */
    SyncTrainingProfile current(UUID userId) {
        return repository.findById(userId).map(p -> {
            TrainingProfile.Answers a = p.getAnswers();
            return new SyncTrainingProfile(p.getId(), name(a.focus()), name(a.experience()), a.daysPerWeek(),
                    a.sessionMinutes(), name(a.gymType()), a.equipment(), a.priorityMuscles(), a.guided(),
                    name(a.sex()), a.birthDate(), a.heightCm(), p.getModifiedAt());
        }).orElse(null);
    }

    private static <T> T parse(String value, Function<String, T> parser) {
        return value == null ? null : parser.apply(value);
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
