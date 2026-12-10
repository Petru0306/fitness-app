package com.odyssey.fitnessapp.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Sign-up allowlist and login limits over real HTTP (with the forwarded client address). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.registration-allowlist=allowed-a@auth-it.invalid, Allowed-B@auth-it.invalid",
                "app.auth.login.max-failures-per-email=3",
                "app.auth.login.max-failures-per-client=4",
        })
class AuthEndpointsIntegrationTest {

    private static final String PASSWORD = "correct-horse-1";

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE email LIKE '%@auth-it.invalid'");
    }

    @Test
    void registrationOnlyForAllowlistedEmails() throws Exception {
        HttpResponse<String> refused = post("/api/auth/register", credentials("stranger@auth-it.invalid", PASSWORD), null);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = 'stranger@auth-it.invalid'", Integer.class))
                .isZero();

        assertThat(post("/api/auth/register", credentials("allowed-a@auth-it.invalid", PASSWORD), null).statusCode())
                .isEqualTo(201);
        assertThat(post("/api/auth/register", credentials("allowed-b@auth-it.invalid", PASSWORD), null).statusCode())
                .as("allowlist is case-insensitive").isEqualTo(201);
    }

    @Test
    void tooManyWrongPasswordsBlockTheAccountEvenWithTheRightOne() throws Exception {
        assertThat(post("/api/auth/register", credentials("allowed-a@auth-it.invalid", PASSWORD), null).statusCode())
                .isEqualTo(201);
        String client = uniqueClient();
        for (int i = 0; i < 3; i++) {
            assertThat(post("/api/auth/login", credentials("allowed-a@auth-it.invalid", "wrong-" + i), client).statusCode())
                    .isEqualTo(401);
        }

        HttpResponse<String> blocked = post("/api/auth/login", credentials("allowed-a@auth-it.invalid", PASSWORD), uniqueClient());
        assertThat(blocked.statusCode()).isEqualTo(429);
        long retryAfter = Long.parseLong(blocked.headers().firstValue("Retry-After").orElseThrow());
        assertThat(retryAfter).isBetween(1L, 15 * 60L);
    }

    @Test
    void tooManyFailuresFromOneClientBlockOnlyThatClient() throws Exception {
        assertThat(post("/api/auth/register", credentials("allowed-b@auth-it.invalid", PASSWORD), null).statusCode())
                .isEqualTo(201);
        String attacker = uniqueClient();
        for (int i = 0; i < 4; i++) {
            post("/api/auth/login", credentials("guess" + i + "@auth-it.invalid", "wrong"), attacker);
        }

        assertThat(post("/api/auth/login", credentials("allowed-b@auth-it.invalid", PASSWORD), attacker).statusCode())
                .isEqualTo(429);
        assertThat(post("/api/auth/login", credentials("allowed-b@auth-it.invalid", PASSWORD), uniqueClient()).statusCode())
                .as("X-Forwarded-For from the local proxy identifies the client").isEqualTo(200);
    }

    private HttpResponse<String> post(String path, String json, String forwardedFor) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    /** A public-looking address per test, so counters from other tests don't interfere. */
    private static String uniqueClient() {
        int n = UUID.randomUUID().hashCode() & 0xFFFF;
        return "203.0." + (n >> 8) + "." + (n & 0xFF);
    }
}
