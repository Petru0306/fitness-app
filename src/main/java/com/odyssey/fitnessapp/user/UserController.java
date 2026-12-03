package com.odyssey.fitnessapp.user;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@Transactional
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(@AuthenticationPrincipal UserPrincipal principal) {
        return UserResponse.from(findCurrentUser(principal));
    }

    @PatchMapping
    public UserResponse updateCurrentUser(@AuthenticationPrincipal UserPrincipal principal,
                                          @Valid @RequestBody UpdateUserRequest request) {
        // Load a managed copy: the principal's User was fetched by the JWT filter outside this
        // transaction, so it is detached. Dirty checking persists the change at commit.
        User user = findCurrentUser(principal);
        user.setWeightUnitPref(WeightUnit.fromDbValue(request.weightUnit()));
        return UserResponse.from(user);
    }

    private User findCurrentUser(UserPrincipal principal) {
        return userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + principal.getId()));
    }
}
