package com.odyssey.fitnessapp.auth;

import com.odyssey.fitnessapp.user.User;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Checks an email and password under the {@link LoginThrottle}. Every place that accepts a password
 * goes through here, so guesses on one count against the others.
 */
@Component
public class PasswordSignIn {

    public sealed interface Result {
    }

    public record Success(User user) implements Result {
    }

    public record WrongCredentials() implements Result {
    }

    /** Too many failures; {@code remaining} until the next attempt is considered. */
    public record Blocked(Duration remaining) implements Result {

        /** Rounded up: retrying exactly after this long must be allowed. */
        public long seconds() {
            return Math.max(1, remaining.toSeconds() + (remaining.toNanosPart() > 0 ? 1 : 0));
        }
    }

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final LoginThrottle loginThrottle;

    public PasswordSignIn(AuthenticationManager authenticationManager, UserRepository userRepository,
                          LoginThrottle loginThrottle) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.loginThrottle = loginThrottle;
    }

    /** {@code client}: the caller's address (from X-Forwarded-For, the proxy being on localhost). */
    public Result attempt(String email, String password, String client) {
        Optional<Duration> wait = loginThrottle.retryAfter(email, client);
        if (wait.isPresent()) {
            return new Blocked(wait.get());
        }
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, password));
        } catch (BadCredentialsException e) {
            loginThrottle.recordFailure(email, client);
            return new WrongCredentials();
        }
        loginThrottle.recordSuccess(email);
        return userRepository.findByEmail(email).<Result>map(Success::new).orElseGet(WrongCredentials::new);
    }
}
