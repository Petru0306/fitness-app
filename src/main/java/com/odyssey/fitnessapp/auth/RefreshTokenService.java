package com.odyssey.fitnessapp.auth;

import com.odyssey.fitnessapp.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues, rotates and revokes refresh tokens. A token is 256 random bits; only its SHA-256 is
 * stored. Each use rotates it (sliding expiry); a used token presented again revokes its whole
 * family, unless it comes within {@code reuseGrace} and its successor was never used — the case
 * of a phone that lost the refresh response and retries.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    /** A rotated pair handed back to the client. */
    public record Issued(String refreshToken, User user) {
    }

    private final RefreshTokenRepository repository;
    private final Duration ttl;
    private final Duration reuseGrace;
    private final Clock clock;

    @Autowired
    public RefreshTokenService(RefreshTokenRepository repository,
                               @Value("${app.auth.refresh-ttl}") Duration ttl,
                               @Value("${app.auth.refresh-reuse-grace}") Duration reuseGrace) {
        this(repository, ttl, reuseGrace, Clock.systemUTC());
    }

    RefreshTokenService(RefreshTokenRepository repository, Duration ttl, Duration reuseGrace, Clock clock) {
        this.repository = repository;
        this.ttl = ttl;
        this.reuseGrace = reuseGrace;
        this.clock = clock;
    }

    /** A new sign-in: a new family. */
    @Transactional
    public String issue(User user) {
        Instant now = clock.instant();
        repository.deleteStale(user.getId(), now.minus(Duration.ofDays(7)));
        return create(user, UUID.randomUUID(), now).raw();
    }

    /**
     * Exchanges a refresh token for a new one. Empty when the token is unknown, expired, revoked
     * or reused (the client must sign in again). Runs in its own transaction so a revocation
     * caused by reuse is committed even though the caller gets a failure.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Issued> rotate(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        Instant now = clock.instant();
        RefreshToken token = repository.findForUpdate(hash(raw)).orElse(null);
        if (token == null || token.getRevokedAt() != null || !token.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }
        if (token.getUsedAt() != null) {
            RefreshToken successor = token.getReplacedBy() == null ? null
                    : repository.findById(token.getReplacedBy()).orElse(null);
            boolean retry = !token.getUsedAt().plus(reuseGrace).isBefore(now)
                    && successor != null && successor.getUsedAt() == null && successor.getRevokedAt() == null;
            if (!retry) {
                log.warn("Refresh token reuse for user {}: revoking its sign-in", token.getUser().getId());
                repository.revokeFamily(token.getFamilyId(), now);
                return Optional.empty();
            }
            // The first answer never arrived: replace the unused successor with a fresh one.
            successor.revoke(now);
        }
        Created next = create(token.getUser(), token.getFamilyId(), now);
        token.markReplaced(next.id(), now);
        return Optional.of(new Issued(next.raw(), token.getUser()));
    }

    /** Sign-out of one device. Unknown tokens are ignored (signing out is idempotent). */
    @Transactional
    public void revoke(String raw) {
        if (raw == null || raw.isBlank()) return;
        repository.findForUpdate(hash(raw)).ifPresent(t -> repository.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    /** Signs the user out everywhere (e.g. after a password change). */
    @Transactional
    public void revokeAll(UUID userId) {
        repository.revokeAllOfUser(userId, clock.instant());
    }

    public Duration ttl() {
        return ttl;
    }

    private record Created(UUID id, String raw) {
    }

    private Created create(User user, UUID familyId, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = repository.save(new RefreshToken(user, familyId, hash(raw), now, now.plus(ttl)));
        return new Created(token.getId(), raw);
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
