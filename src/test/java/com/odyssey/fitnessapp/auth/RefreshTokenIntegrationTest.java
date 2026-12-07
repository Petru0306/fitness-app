package com.odyssey.fitnessapp.auth;

import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Refresh token rotation, reuse detection and revocation, on the real database. */
@SpringBootTest
class RefreshTokenIntegrationTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Autowired private RefreshTokenRepository repository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private final List<UUID> userIds = new ArrayList<>();
    private final MutableClock clock = new MutableClock();
    private RefreshTokenService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, Duration.ofDays(60), Duration.ofSeconds(60), clock);
        user = newUser();
    }

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @Test
    void eachUseRotatesAndExtendsTheSession() {
        String first = issue();
        clock.advance(Duration.ofDays(50));
        String second = rotate(first);
        assertThat(second).isNotNull().isNotEqualTo(first);
        // Sliding expiry: 50 days later the new token still has its full 60 days.
        clock.advance(Duration.ofDays(50));
        assertThat(rotate(second)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ? AND token_hash = ?",
                Integer.class, user.getId(), first)).isZero(); // only hashes are stored
    }

    @Test
    void aStolenTokenUsedAfterTheOwnerRefreshedEndsTheWholeSignIn() {
        String original = issue();
        String owners = rotate(original);
        clock.advance(Duration.ofMinutes(5));

        assertThat(rotate(original)).isNull();  // the copy is replayed
        assertThat(rotate(owners)).isNull();    // and the owner's chain is revoked too
    }

    @Test
    void aRetryAfterALostResponseGetsAFreshTokenWithinTheGracePeriod() {
        String original = issue();
        String lost = rotate(original);          // the phone never receives this one
        clock.advance(Duration.ofSeconds(20));
        String retried = rotate(original);

        assertThat(retried).isNotNull().isNotEqualTo(lost);
        assertThat(rotate(lost)).isNull();        // the lost one can't be used afterwards
        assertThat(rotate(retried)).isNotNull();  // and the session carries on
    }

    @Test
    void noGraceOnceTheSuccessorWasUsed() {
        String original = issue();
        String next = rotate(original);
        assertThat(rotate(next)).isNotNull();
        clock.advance(Duration.ofSeconds(5));
        assertThat(rotate(original)).isNull();
    }

    @Test
    void expiredUnknownAndBlankTokensAreRefused() {
        String token = issue();
        clock.advance(Duration.ofDays(60).plusSeconds(1));
        assertThat(rotate(token)).isNull();
        assertThat(rotate("not-a-token")).isNull();
        assertThat(rotate(" ")).isNull();
        assertThat(rotate(null)).isNull();
    }

    @Test
    void signingOutEndsOnlyThatDevicesSession() {
        String phone = issue();
        String tablet = issue();
        revoke(phone);
        revoke(phone);          // idempotent
        revoke("unknown");

        assertThat(rotate(phone)).isNull();
        String tabletNext = rotate(tablet);
        assertThat(tabletNext).isNotNull();

        tx.executeWithoutResult(s -> service.revokeAll(user.getId()));
        assertThat(rotate(tabletNext)).isNull();
        assertThat(rotate(issue())).isNotNull(); // a new sign-in after "everywhere" still works
    }

    private void revoke(String raw) {
        tx.executeWithoutResult(s -> service.revoke(raw));
    }

    private String issue() {
        return tx.execute(s -> service.issue(userRepository.findById(user.getId()).orElseThrow()));
    }

    private String rotate(String raw) {
        // Built by hand (for the clock), so not proxied: each call gets the transaction the bean would have.
        return tx.execute(s -> service.rotate(raw).map(RefreshTokenService.Issued::refreshToken).orElse(null));
    }

    private User newUser() {
        User u = userRepository.save(new User("refresh-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }
}
