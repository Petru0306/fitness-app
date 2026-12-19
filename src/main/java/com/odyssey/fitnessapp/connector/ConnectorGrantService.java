package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Connections of AI apps to accounts and their tokens. All tokens are 256 random bits kept only as
 * SHA-256 and checked in the database on every call, so revoking a connection works at once.
 *
 * <p>Codes and refresh tokens work once. A second use means a copy is in other hands, so it ends the
 * whole connection, except a refresh retried within {@code reuseGrace} whose answer was never used.
 * Failures are returned, not thrown: the revocation they cause has to be committed.
 */
@Service
public class ConnectorGrantService {

    private static final Logger log = LoggerFactory.getLogger(ConnectorGrantService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration CODE_TTL = Duration.ofMinutes(2);
    /** How precisely "last used" is kept, to not write on every call. */
    private static final Duration USE_PRECISION = Duration.ofMinutes(1);

    private static final String CODE = "code";
    private static final String ACCESS = "access";
    private static final String REFRESH = "refresh";

    public record Tokens(String accessToken, String refreshToken, Duration accessTtl, Set<ConnectorScope> scopes) {
    }

    /** Who a valid access token speaks for. */
    public record Access(UUID grantId, UUID userId, Set<ConnectorScope> scopes) {
    }

    public record Connection(UUID id, ConnectorClient client, Set<ConnectorScope> scopes, OffsetDateTime connectedAt,
                             OffsetDateTime lastUsedAt) {
    }

    private record StoredToken(UUID id, UUID grantId, UUID userId, String clientKey, Set<ConnectorScope> scopes,
                               OffsetDateTime expiresAt, OffsetDateTime usedAt, UUID replacedBy, String codeChallenge,
                               String redirectUri, OffsetDateTime grantRevokedAt) {
    }

    private final JdbcClient jdbc;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final Duration reuseGrace;
    private final Clock clock;

    @Autowired
    public ConnectorGrantService(JdbcClient jdbc,
                                 @Value("${app.connector.access-ttl}") Duration accessTtl,
                                 @Value("${app.connector.refresh-ttl}") Duration refreshTtl,
                                 @Value("${app.connector.refresh-reuse-grace}") Duration reuseGrace) {
        this(jdbc, accessTtl, refreshTtl, reuseGrace, Clock.systemUTC());
    }

    ConnectorGrantService(JdbcClient jdbc, Duration accessTtl, Duration refreshTtl, Duration reuseGrace, Clock clock) {
        this.jdbc = jdbc;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.reuseGrace = reuseGrace;
        this.clock = clock;
    }

    /** The user agreed: an authorization code the app exchanges for tokens. */
    @Transactional
    public String approve(UUID userId, ConnectorClient client, Set<ConnectorScope> scopes, String codeChallenge,
                          String redirectUri) {
        OffsetDateTime now = now();
        deleteStale(userId, now);
        UUID grantId = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO connector_grants (id, user_id, client_key, scopes, created_at)
                        VALUES (:id, :userId, :client, string_to_array(:scopes, ' '), :now)
                        """)
                .param("id", grantId).param("userId", userId).param("client", client.toDbValue())
                .param("scopes", ConnectorScope.join(scopes)).param("now", now)
                .update();
        return insert(grantId, CODE, CODE_TTL, now, codeChallenge, redirectUri).raw();
    }

    @Transactional
    public Optional<Tokens> exchangeCode(ConnectorClient client, String code, String redirectUri, String verifier) {
        OffsetDateTime now = now();
        StoredToken stored = lock(code, CODE).orElse(null);
        if (stored == null || stored.grantRevokedAt() != null || !stored.clientKey().equals(client.toDbValue())) {
            return Optional.empty();
        }
        if (stored.usedAt() != null) {
            revokeForReuse(stored, now);
            return Optional.empty();
        }
        // Used up whatever comes next: a code gets one try.
        markUsed(stored.id(), null, now);
        boolean proven = MessageDigest.isEqual(challengeOf(verifier).getBytes(StandardCharsets.US_ASCII),
                stored.codeChallenge().getBytes(StandardCharsets.US_ASCII));
        if (!proven || !stored.expiresAt().isAfter(now) || !stored.redirectUri().equals(redirectUri)) {
            return Optional.empty();
        }
        jdbc.sql("UPDATE connector_grants SET activated_at = :now WHERE id = :id")
                .param("now", now).param("id", stored.grantId()).update();
        return Optional.of(tokens(stored, insert(stored.grantId(), REFRESH, refreshTtl, now, null, null), now));
    }

    @Transactional
    public Optional<Tokens> refresh(ConnectorClient client, String refreshToken) {
        OffsetDateTime now = now();
        StoredToken stored = lock(refreshToken, REFRESH).orElse(null);
        if (stored == null || stored.grantRevokedAt() != null || !stored.clientKey().equals(client.toDbValue())
                || !stored.expiresAt().isAfter(now)) {
            return Optional.empty();
        }
        if (stored.usedAt() != null) {
            boolean retry = !stored.usedAt().plus(reuseGrace).isBefore(now) && useUpUnused(stored.replacedBy(), now);
            if (!retry) {
                revokeForReuse(stored, now);
                return Optional.empty();
            }
        }
        Created next = insert(stored.grantId(), REFRESH, refreshTtl, now, null, null);
        markUsed(stored.id(), next.id(), now);
        return Optional.of(tokens(stored, next, now));
    }

    /** Whom the access token speaks for; empty when unknown, expired or its connection was revoked. */
    @Transactional
    public Optional<Access> authenticate(String accessToken) {
        OffsetDateTime now = now();
        Optional<Access> access = jdbc.sql("""
                        SELECT g.id, g.user_id, g.scopes FROM connector_tokens t JOIN connector_grants g ON g.id = t.grant_id
                        WHERE t.token_hash = :hash AND t.kind = 'access' AND t.expires_at > :now AND g.revoked_at IS NULL
                        """)
                .param("hash", hash(accessToken)).param("now", now)
                .query((rs, n) -> new Access(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), scopes(rs)))
                .optional();
        access.ifPresent(a -> jdbc.sql("""
                        UPDATE connector_grants SET last_used_at = :now
                        WHERE id = :id AND (last_used_at IS NULL OR last_used_at < :before)
                        """)
                .param("now", now).param("id", a.grantId()).param("before", now.minus(USE_PRECISION)).update());
        return access;
    }

    /** The account's live connections, newest first; without those that were left to expire. */
    @Transactional(readOnly = true)
    public List<Connection> connections(UUID userId) {
        return jdbc.sql("""
                        SELECT g.* FROM connector_grants g
                        WHERE g.user_id = :userId AND g.activated_at IS NOT NULL AND g.revoked_at IS NULL
                          AND EXISTS (SELECT 1 FROM connector_tokens t
                                      WHERE t.grant_id = g.id AND t.kind = 'refresh' AND t.used_at IS NULL AND t.expires_at > :now)
                        ORDER BY g.activated_at DESC
                        """)
                .param("userId", userId).param("now", now())
                .query((rs, n) -> new Connection(rs.getObject("id", UUID.class),
                        ConnectorClient.fromDbValue(rs.getString("client_key")), scopes(rs),
                        rs.getObject("activated_at", OffsetDateTime.class), rs.getObject("last_used_at", OffsetDateTime.class)))
                .list();
    }

    /** Ends a connection; its tokens stop working immediately. */
    @Transactional
    public void disconnect(UUID userId, UUID connectionId) {
        int changed = jdbc.sql("""
                        UPDATE connector_grants SET revoked_at = coalesce(revoked_at, :now) WHERE id = :id AND user_id = :userId
                        """)
                .param("now", now()).param("id", connectionId).param("userId", userId).update();
        if (changed == 0) {
            throw new ResourceNotFoundException("Connection not found: " + connectionId);
        }
    }

    private Tokens tokens(StoredToken stored, Created refresh, OffsetDateTime now) {
        return new Tokens(insert(stored.grantId(), ACCESS, accessTtl, now, null, null).raw(), refresh.raw(), accessTtl,
                stored.scopes());
    }

    private void revokeForReuse(StoredToken stored, OffsetDateTime now) {
        log.warn("Connector token reuse for user {}: ending connection {}", stored.userId(), stored.grantId());
        jdbc.sql("UPDATE connector_grants SET revoked_at = :now WHERE id = :id")
                .param("now", now).param("id", stored.grantId()).update();
    }

    /** Locked: two exchanges of the same token must not both succeed. */
    private Optional<StoredToken> lock(String raw, String kind) {
        return jdbc.sql("""
                        SELECT t.*, g.user_id, g.client_key, g.scopes, g.revoked_at
                        FROM connector_tokens t JOIN connector_grants g ON g.id = t.grant_id
                        WHERE t.token_hash = :hash AND t.kind = :kind
                        FOR UPDATE
                        """)
                .param("hash", hash(raw)).param("kind", kind)
                .query((rs, n) -> new StoredToken(rs.getObject("id", UUID.class), rs.getObject("grant_id", UUID.class),
                        rs.getObject("user_id", UUID.class), rs.getString("client_key"), scopes(rs),
                        rs.getObject("expires_at", OffsetDateTime.class), rs.getObject("used_at", OffsetDateTime.class),
                        rs.getObject("replaced_by", UUID.class), rs.getString("code_challenge"), rs.getString("redirect_uri"),
                        rs.getObject("revoked_at", OffsetDateTime.class)))
                .optional();
    }

    private void markUsed(UUID tokenId, UUID replacedBy, OffsetDateTime now) {
        jdbc.sql("UPDATE connector_tokens SET used_at = :now, replaced_by = cast(:by AS uuid) WHERE id = :id")
                .param("now", now).param("by", replacedBy == null ? null : replacedBy.toString()).param("id", tokenId)
                .update();
    }

    private boolean useUpUnused(UUID tokenId, OffsetDateTime now) {
        return tokenId != null && jdbc.sql("UPDATE connector_tokens SET used_at = :now WHERE id = :id AND used_at IS NULL")
                .param("now", now).param("id", tokenId).update() == 1;
    }

    private record Created(UUID id, String raw) {
    }

    private Created insert(UUID grantId, String kind, Duration ttl, OffsetDateTime now, String challenge, String redirectUri) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO connector_tokens (id, grant_id, kind, token_hash, created_at, expires_at, code_challenge, redirect_uri)
                        VALUES (:id, :grantId, :kind, :hash, :now, :expires, :challenge, :redirectUri)
                        """)
                .param("id", id).param("grantId", grantId).param("kind", kind).param("hash", hash(raw))
                .param("now", now).param("expires", now.plus(ttl))
                .param("challenge", challenge).param("redirectUri", redirectUri)
                .update();
        return new Created(id, raw);
    }

    /** Housekeeping on each new consent: what can no longer be used for anything. */
    private void deleteStale(UUID userId, OffsetDateTime now) {
        jdbc.sql("""
                        DELETE FROM connector_grants
                        WHERE user_id = :userId
                          AND (revoked_at < :monthAgo OR (activated_at IS NULL AND created_at < :dayAgo))
                        """)
                .param("userId", userId).param("monthAgo", now.minusDays(30)).param("dayAgo", now.minusDays(1)).update();
        jdbc.sql("""
                        DELETE FROM connector_tokens t USING connector_grants g
                        WHERE g.id = t.grant_id AND g.user_id = :userId AND t.expires_at < :weekAgo
                        """)
                .param("userId", userId).param("weekAgo", now.minusDays(7)).update();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private static Set<ConnectorScope> scopes(ResultSet rs) throws SQLException {
        Array array = rs.getArray("scopes");
        return ConnectorScope.parse(Arrays.asList((String[]) array.getArray()));
    }

    static String challengeOf(String verifier) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
    }

    private static String hash(String raw) {
        return HexFormat.of().formatHex(sha256(raw));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
