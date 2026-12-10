package com.odyssey.fitnessapp.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits wrong-password attempts: at most {@code maxPerEmail} failures per account and
 * {@code maxPerClient} per client address within a sliding {@code window}. Past either limit,
 * login answers 429 (even with the right password) until the oldest failure leaves the window.
 * A successful login clears the account's failures.
 *
 * <p>In memory: a restart resets the counters, acceptable for a single server. Signed-in phones
 * are unaffected by a lockout (they renew with refresh tokens, not passwords).
 */
@Component
public class LoginThrottle {

    /** Past this many tracked keys, expired ones are swept on the next failure. */
    private static final int SWEEP_THRESHOLD = 10_000;

    private final int maxPerEmail;
    private final int maxPerClient;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    @Autowired
    public LoginThrottle(@Value("${app.auth.login.max-failures-per-email:5}") int maxPerEmail,
                         @Value("${app.auth.login.max-failures-per-client:20}") int maxPerClient,
                         @Value("${app.auth.login.failure-window:15m}") Duration window) {
        this(maxPerEmail, maxPerClient, window, Clock.systemUTC());
    }

    LoginThrottle(int maxPerEmail, int maxPerClient, Duration window, Clock clock) {
        if (maxPerEmail < 1 || maxPerClient < 1 || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("Login throttle limits and window must be positive");
        }
        this.maxPerEmail = maxPerEmail;
        this.maxPerClient = maxPerClient;
        this.window = window;
        this.clock = clock;
    }

    /** How long until a login for this account from this client may be tried; empty = allowed now. */
    public Optional<Duration> retryAfter(String email, String client) {
        Instant now = clock.instant();
        Duration wait = max(wait(emailKey(email), maxPerEmail, now), wait(clientKey(client), maxPerClient, now));
        return wait.isZero() ? Optional.empty() : Optional.of(wait);
    }

    public void recordFailure(String email, String client) {
        Instant now = clock.instant();
        if (failures.size() > SWEEP_THRESHOLD) {
            sweep(now);
        }
        record(emailKey(email), maxPerEmail, now);
        record(clientKey(client), maxPerClient, now);
    }

    public void recordSuccess(String email) {
        failures.remove(emailKey(email));
    }

    private Duration wait(String key, int limit, Instant now) {
        Deque<Instant> times = failures.get(key);
        if (times == null) {
            return Duration.ZERO;
        }
        synchronized (times) {
            prune(times, now);
            if (times.size() < limit) {
                return Duration.ZERO;
            }
            // Blocked until enough failures expire to drop below the limit.
            Instant oldestCounted = times.stream().skip(times.size() - limit).findFirst().orElseThrow();
            return Duration.between(now, oldestCounted.plus(window));
        }
    }

    private void record(String key, int limit, Instant now) {
        Deque<Instant> times = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now);
            times.addLast(now);
            // Only the newest `limit` failures matter for the decision.
            while (times.size() > limit) {
                times.removeFirst();
            }
        }
    }

    private void prune(Deque<Instant> times, Instant now) {
        Instant cutoff = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
            times.removeFirst();
        }
    }

    private void sweep(Instant now) {
        failures.entrySet().removeIf(entry -> {
            Deque<Instant> times = entry.getValue();
            synchronized (times) {
                prune(times, now);
                return times.isEmpty();
            }
        });
    }

    private static Duration max(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private static String emailKey(String email) {
        return "email:" + email.trim().toLowerCase(Locale.ROOT);
    }

    private static String clientKey(String client) {
        return "client:" + client;
    }
}
