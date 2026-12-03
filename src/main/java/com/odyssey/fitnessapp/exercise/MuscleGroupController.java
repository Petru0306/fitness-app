package com.odyssey.fitnessapp.exercise;

import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/muscle-groups")
@Transactional(readOnly = true)
public class MuscleGroupController {

    private final MuscleGroupRepository muscleGroupRepository;

    public MuscleGroupController(MuscleGroupRepository muscleGroupRepository) {
        this.muscleGroupRepository = muscleGroupRepository;
    }

    @GetMapping
    public List<MuscleGroupResponse> listMuscleGroups() {
        return muscleGroupRepository.findAll(Sort.by("name")).stream()
                .map(mg -> new MuscleGroupResponse(mg.getId(), mg.getName()))
                .toList();
    }
}
