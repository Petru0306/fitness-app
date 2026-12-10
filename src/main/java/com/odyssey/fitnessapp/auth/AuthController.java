package com.odyssey.fitnessapp.auth;

import com.odyssey.fitnessapp.common.ErrorResponse;
import com.odyssey.fitnessapp.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokens;
    private final RegistrationPolicy registrationPolicy;
    private final LoginThrottle loginThrottle;

    public AuthController(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           JwtService jwtService,
                           AuthenticationManager authenticationManager,
                           RefreshTokenService refreshTokens,
                           RegistrationPolicy registrationPolicy,
                           LoginThrottle loginThrottle) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.refreshTokens = refreshTokens;
        this.registrationPolicy = registrationPolicy;
        this.loginThrottle = loginThrottle;
    }

    /** 403 when the email isn't allowed to sign up (checked first: says nothing about existing accounts). */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        if (!registrationPolicy.mayRegister(request.email())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse("Registration is not open for this email"));
        }
        if (userRepository.existsByEmail(request.email())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        User user = new User(request.email(), passwordEncoder.encode(request.password()));
        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED).body(signIn(user));
    }

    /**
     * 401 for a wrong email or password; 429 with Retry-After (seconds) after too many of them
     * for this account or from this client, see {@link LoginThrottle}.
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        // Behind the proxy, the client's address comes from X-Forwarded-For
        // (server.forward-headers-strategy=native, the proxy being on localhost).
        String client = http.getRemoteAddr();
        Optional<Duration> wait = loginThrottle.retryAfter(request.email(), client);
        if (wait.isPresent()) {
            return tooManyAttempts(wait.get());
        }
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (BadCredentialsException e) {
            loginThrottle.recordFailure(request.email(), client);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        loginThrottle.recordSuccess(request.email());

        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        return ResponseEntity.ok(signIn(user));
    }

    /** A new token pair for a valid refresh token (which is used up); 401 means "sign in again". */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return refreshTokens.rotate(request.refreshToken())
                .map(issued -> ResponseEntity.ok(new AuthResponse(
                        jwtService.generateToken(issued.user()), issued.refreshToken(), jwtService.expirationSeconds())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    /** Ends this device's session: its refresh token stops working. Always 204. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokens.revoke(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    private static ResponseEntity<ErrorResponse> tooManyAttempts(Duration wait) {
        // Rounded up: retrying exactly after Retry-After must be allowed.
        long seconds = Math.max(1, wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0));
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(new ErrorResponse("Too many failed sign-in attempts, try again later"));
    }

    private AuthResponse signIn(User user) {
        return new AuthResponse(jwtService.generateToken(user), refreshTokens.issue(user), jwtService.expirationSeconds());
    }
}
