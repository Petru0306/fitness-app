package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import com.odyssey.fitnessapp.user.WeightUnit;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/personal-records")
@Transactional(readOnly = true)
public class PersonalRecordController {

    /** Higher value wins; on a tie, the record achieved first keeps it. */
    private static final BinaryOperator<PersonalRecord> BETTER = (a, b) -> {
        int byValue = a.getValue().compareTo(b.getValue());
        if (byValue != 0) {
            return byValue > 0 ? a : b;
        }
        return a.getAchievedAt().isAfter(b.getAchievedAt()) ? b : a;
    };

    private final PersonalRecordRepository personalRecordRepository;

    public PersonalRecordController(PersonalRecordRepository personalRecordRepository) {
        this.personalRecordRepository = personalRecordRepository;
    }

    @GetMapping
    public List<PersonalRecordResponse> listPersonalRecords(@AuthenticationPrincipal UserPrincipal principal) {
        WeightUnit unit = principal.getUser().getWeightUnitPref();
        return personalRecordRepository.findAllByUserId(principal.getId()).stream()
                .map(pr -> new PersonalRecordResponse(pr.getExercise().getId(), pr.getExercise().getName(),
                        pr.getExercise().getMuscleGroup().getName(), pr.getRecordType().toDbValue(),
                        unit.fromKg(pr.getValue()), unit.toDbValue(), pr.getAchievedAt()))
                .toList();
    }

    @GetMapping("/by-muscle-group")
    public List<MuscleGroupRecordResponse> listByMuscleGroup(@AuthenticationPrincipal UserPrincipal principal) {
        WeightUnit unit = principal.getUser().getWeightUnitPref();
        record Key(String muscleGroup, RecordType recordType) {
        }

        Map<Key, Optional<PersonalRecord>> best = personalRecordRepository.findAllByUserId(principal.getId()).stream()
                .collect(Collectors.groupingBy(
                        pr -> new Key(pr.getExercise().getMuscleGroup().getName(), pr.getRecordType()),
                        Collectors.reducing(BETTER)));

        return best.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Key, Optional<PersonalRecord>> e) -> e.getKey().muscleGroup())
                        .thenComparing(e -> e.getKey().recordType()))
                .map(e -> e.getValue().orElseThrow())
                .map(pr -> new MuscleGroupRecordResponse(pr.getExercise().getMuscleGroup().getName(),
                        pr.getRecordType().toDbValue(), unit.fromKg(pr.getValue()), unit.toDbValue(),
                        pr.getExercise().getId(), pr.getExercise().getName(), pr.getAchievedAt()))
                .toList();
    }
}
