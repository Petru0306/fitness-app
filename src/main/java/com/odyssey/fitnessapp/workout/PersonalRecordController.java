package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/personal-records")
public class PersonalRecordController {

    private final PersonalRecordRepository personalRecordRepository;

    public PersonalRecordController(PersonalRecordRepository personalRecordRepository) {
        this.personalRecordRepository = personalRecordRepository;
    }

    @GetMapping
    public List<PersonalRecordResponse> listPersonalRecords(@AuthenticationPrincipal UserPrincipal principal) {
        return personalRecordRepository.findAllByUserId(principal.getId()).stream()
                .map(pr -> new PersonalRecordResponse(pr.getExercise().getId(), pr.getExercise().getName(),
                        pr.getRecordType().toDbValue(), pr.getValue(), pr.getAchievedAt()))
                .toList();
    }
}
