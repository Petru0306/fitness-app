package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.auth.JwtService;
import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.workout.WorkoutSession;
import com.odyssey.fitnessapp.workout.WorkoutSessionRepository;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The AI connector over real HTTP: sign-in and consent, tokens, and the tools through an MCP client. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.connector.public-url=https://odyssey.test", "app.auth.login.max-failures-per-email=3"})
@ExtendWith(OutputCaptureExtension.class)
class ConnectorIntegrationTest {

    private static final String PASSWORD = "correct-horse-1";
    private static final String VERIFIER = "verifier-verifier-verifier-verifier-verifier-1";
    private static final String ALL = "training:read plans:write nutrition:read";

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JwtService jwt;
    @Autowired private ExerciseRepository exercises;
    @Autowired private WorkoutSessionRepository sessions;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private User user;
    private User stranger;

    @BeforeEach
    void setUp() {
        user = users.save(new User("mcp-" + UUID.randomUUID() + "@mcp-it.invalid", encoder.encode(PASSWORD)));
        stranger = users.save(new User("mcp-" + UUID.randomUUID() + "@mcp-it.invalid", encoder.encode(PASSWORD)));
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM workout_sessions WHERE user_id IN (SELECT id FROM users WHERE email LIKE '%@mcp-it.invalid')");
        jdbc.update("DELETE FROM routines WHERE user_id IN (SELECT id FROM users WHERE email LIKE '%@mcp-it.invalid')");
        jdbc.update("DELETE FROM users WHERE email LIKE '%@mcp-it.invalid'");
    }

    @Test
    void discoveryLeadsFromTheRefusalToTheSignInPage() throws Exception {
        HttpResponse<String> refused = mcpPing(null);
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(refused.headers().firstValue("WWW-Authenticate").orElseThrow())
                .contains("resource_metadata=\"https://odyssey.test/.well-known/oauth-protected-resource/mcp\"").contains(ALL);

        JsonNode resource = json.readTree(get("/.well-known/oauth-protected-resource/mcp", null).body());
        assertThat(resource.get("resource").asString()).isEqualTo("https://odyssey.test/mcp");
        JsonNode server = json.readTree(get("/.well-known/oauth-authorization-server", null).body());
        assertThat(server.get("issuer").asString()).isEqualTo(resource.get("authorization_servers").get(0).asString());
        assertThat(server.get("code_challenge_methods_supported").toString()).isEqualTo("[\"S256\"]");
        assertThat(server.get("token_endpoint_auth_methods_supported").toString()).isEqualTo("[\"none\"]");
        assertThat(server.get("client_id_metadata_document_supported").asBoolean()).isTrue();

        HttpResponse<String> page = get("/oauth/authorize?" + form(request(Map.of("state", "\"><script>alert(1)</script>"))), null);
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("Conectezi Claude la Odyssey?").contains("value=\"plans:write\" checked")
                .contains("value=\"nutrition:read\">").doesNotContain("<script");
        assertThat(page.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("frame-ancestors 'none'");
    }

    @Test
    void onlyTheKnownAppsAtTheirOwnAddress() throws Exception {
        for (Map<String, String> bad : List.of(Map.of("client_id", "https://evil.test/client"),
                Map.of("redirect_uri", "https://evil.test/cb"),
                Map.of("redirect_uri", "https://claude.ai/api/mcp/auth_callback/../evil"))) {
            HttpResponse<String> page = get("/oauth/authorize?" + form(request(bad)), null);
            assertThat(page.statusCode()).isEqualTo(400);
            assertThat(page.headers().firstValue("Location")).isEmpty();
        }
        Map<String, String> noPkce = request(Map.of("state", "s1"));
        noPkce.remove("code_challenge");
        assertThat(answer(get("/oauth/authorize?" + form(noPkce), null)))
                .containsEntry("error", "invalid_request").containsEntry("state", "s1").containsEntry("iss", "https://odyssey.test");
        assertThat(answer(get("/oauth/authorize?" + form(request(Map.of("resource", "https://other.test/mcp"))), null)))
                .containsEntry("error", "invalid_target");
        assertThat(answer(post("/oauth/authorize", request(Map.of("decision", "deny"))))).containsEntry("error", "access_denied");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM connector_grants WHERE user_id = ?", Integer.class, user.getId())).isZero();
    }

    @Test
    void wrongPasswordsCountTowardsTheLoginLimit() throws Exception {
        Map<String, String> guess = request(Map.of("decision", "allow", "email", user.getEmail(), "password", "wrong"));
        for (int i = 0; i < 3; i++) {
            assertThat(post("/oauth/authorize", guess).statusCode()).isEqualTo(401);
        }
        guess.put("password", PASSWORD);
        HttpResponse<String> blocked = post("/oauth/authorize", guess);
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).doesNotContain(PASSWORD);
    }

    @Test
    void aCodeNeedsItsVerifierAndWorksOnce() throws Exception {
        String stolen = approve("plans:write");
        assertThat(exchange(stolen, VERIFIER + "x").statusCode()).isEqualTo(400);
        assertThat(exchange(stolen, VERIFIER).statusCode()).as("a failed try uses the code up").isEqualTo(400);

        String code = approve("plans:write");
        JsonNode tokens = json.readTree(exchange(code, VERIFIER).body());
        assertThat(tokens.get("scope").asString()).isEqualTo("training:read plans:write");
        assertThat(mcpPing(tokens.get("access_token").asString()).statusCode()).isEqualTo(200);

        assertThat(exchange(code, VERIFIER).body()).contains("invalid_grant");
        assertThat(mcpPing(tokens.get("access_token").asString()).statusCode()).as("a replayed code ends the connection").isEqualTo(401);

        assertThat(jdbc.queryForList("SELECT token_hash FROM connector_tokens", String.class))
                .doesNotContain(code, tokens.get("access_token").asString(), tokens.get("refresh_token").asString());
    }

    @Test
    void refreshTokensRotateAndAReplayEndsTheConnection() throws Exception {
        JsonNode first = connect();
        String firstRefresh = first.get("refresh_token").asString();
        JsonNode lost = json.readTree(refresh(firstRefresh).body());
        JsonNode second = json.readTree(refresh(firstRefresh).body());
        assertThat(second.get("refresh_token")).as("a retry within the grace period").isNotNull();
        assertThat(refresh(lost.get("refresh_token").asString()).statusCode()).as("the lost answer is void").isEqualTo(400);
        assertThat(mcpPing(second.get("access_token").asString()).statusCode()).isEqualTo(401);

        JsonNode tokens = connect();
        String old = tokens.get("refresh_token").asString();
        JsonNode next = json.readTree(refresh(old).body());
        jdbc.update("UPDATE connector_tokens SET used_at = used_at - interval '5 minutes' WHERE used_at IS NOT NULL");
        assertThat(refresh(old).statusCode()).isEqualTo(400);
        assertThat(refresh(next.get("refresh_token").asString()).statusCode()).isEqualTo(400);
    }

    @Test
    void phoneAndConnectorTokensDoNotMix() throws Exception {
        String access = connect().get("access_token").asString();
        assertThat(mcpPing(jwt.generateToken(user)).statusCode()).isEqualTo(401);
        assertThat(get("/api/routines", access).statusCode()).isEqualTo(403);
        assertThat(get("/api/connections", access).statusCode()).isEqualTo(403);
    }

    @Test
    void theOwnerSeesAndEndsAConnection() throws Exception {
        String access = connect().get("access_token").asString();
        approve("plans:write"); // agreed, never picked up by the app: not a connection
        JsonNode mine = json.readTree(get("/api/connections", jwt.generateToken(user)).body());
        assertThat(mine.get("mcpUrl").asString()).isEqualTo("https://odyssey.test/mcp");
        assertThat(mine.get("connections")).hasSize(1);
        assertThat(mine.get("connections").get(0).get("app").asString()).isEqualTo("Claude");
        String id = mine.get("connections").get(0).get("id").asString();

        assertThat(json.readTree(get("/api/connections", jwt.generateToken(stranger)).body()).get("connections")).isEmpty();
        assertThat(delete("/api/connections/" + id, jwt.generateToken(stranger))).isEqualTo(404);
        assertThat(mcpPing(access).statusCode()).isEqualTo(200);

        assertThat(delete("/api/connections/" + id, jwt.generateToken(user))).isEqualTo(204);
        assertThat(mcpPing(access).statusCode()).isEqualTo(401);
        assertThat(json.readTree(get("/api/connections", jwt.generateToken(user)).body()).get("connections")).isEmpty();
    }

    @Test
    void readsOnlyThisAccountsTraining() throws Exception {
        Exercise bench = bench();
        finishedWorkout(user, bench, "60", 8);
        finishedWorkout(stranger, bench, "200", 5);
        WorkoutSession open = new WorkoutSession(user, null);
        open.addSet(bench, 1, new BigDecimal("300"), 1, false);
        sessions.saveAndFlush(open);

        try (McpSyncClient client = client(connect().get("access_token").asString())) {
            client.initialize();
            assertThat(client.listTools().tools()).extracting(McpSchema.Tool::name).contains("list_workouts", "create_split", "get_nutrition")
                    .noneMatch(n -> n.contains("delete") || n.contains("update") || n.contains("photo"));
            assertThat(client.listTools().tools()).filteredOn(t -> !t.annotations().readOnlyHint())
                    .extracting(McpSchema.Tool::name).containsExactlyInAnyOrder("create_routine", "create_split");

            JsonNode workouts = json.readTree(ok(client, "list_workouts", Map.of()));
            assertThat(workouts.get("workouts")).hasSize(1);
            JsonNode set = workouts.get("workouts").get(0).get("exercises").get(0).get("sets").get(0);
            assertThat(set.get("weight").decimalValue()).isEqualByComparingTo("60");
            assertThat(workouts.get("workouts").get(0).get("minutes").asInt()).isEqualTo(50);

            JsonNode progress = json.readTree(ok(client, "get_exercise_progress", Map.of("exercise_id", bench.getId().toString())));
            assertThat(progress.get("days")).hasSize(1);
            assertThat(progress.get("days").get(0).get("best_estimated1rm").decimalValue()).isEqualByComparingTo("76");

            JsonNode weeks = json.readTree(ok(client, "get_muscle_progress", Map.of())).get("weeks");
            assertThat(weeks).hasSize(1);
            assertThat(weeks.get(0).get("volume").asInt()).isEqualTo(480);

            assertThat(ok(client, "search_exercises", Map.of("query", "bench press", "equipment", "barbell"))).contains("Bench Press");
            ok(client, "get_personal_records", Map.of());

            assertThat(failure(client, "list_workouts", Map.of("from", "2026-05-02", "to", "2026-05-01"))).contains("from must not be after to");
            assertThat(failure(client, "get_nutrition", Map.of())).contains("did not allow");
            assertThat(failure(client, "get_body_weight", Map.of())).contains("did not allow");
        }
    }

    @Test
    void nutritionOnlyWhenTicked() throws Exception {
        jdbc.update("""
                INSERT INTO food_log_entries (id, user_id, logged_on, meal, food_name, quantity_g, kcal_per_100g, protein_per_100g,
                                              carbs_per_100g, fat_per_100g, modified_at)
                VALUES (gen_random_uuid(), ?, current_date, 'lunch', 'Orez', 250, 130, 2.7, 28, 0.3, now())
                """, user.getId());
        String code = approve("nutrition:read");
        try (McpSyncClient client = client(json.readTree(exchange(code, VERIFIER).body()).get("access_token").asString())) {
            client.initialize();
            JsonNode day = json.readTree(ok(client, "get_nutrition", Map.of())).get("days").get(0);
            assertThat(day.get("kcal").asInt()).isEqualTo(325);
            assertThat(json.readTree(ok(client, "get_body_weight", Map.of())).get("days")).isEmpty();
            assertThat(failure(client, "create_routine", Map.of("name", "X", "exercises", List.of(exercise(bench().getId(), 3, 8)))))
                    .contains("did not allow");
        }
    }

    @Test
    void aNewSplitReachesThePhoneInactiveAndWhole() throws Exception {
        UUID bench = bench().getId();
        try (McpSyncClient client = client(connect().get("access_token").asString())) {
            client.initialize();
            Map<String, Object> good = Map.of("name", "Ziua A", "exercises", List.of(exercise(bench, 3, 8)));
            Map<String, Object> unknown = Map.of("name", "Ziua B", "exercises", List.of(exercise(UUID.randomUUID(), 3, 8)));
            assertThat(failure(client, "create_split", Map.of("name", "Plan", "days", List.of(good, unknown)))).contains("Unknown exercise id");
            assertThat(count("routines")).as("nothing of a failed split stays").isZero();

            ok(client, "create_split", Map.of("name", "Plan", "days", List.of(good, good)));
        }
        JsonNode pull = json.readTree(get("/api/sync/pull", jwt.generateToken(user)).body());
        assertThat(pull.get("routines")).hasSize(2);
        assertThat(pull.get("splits")).hasSize(1);
        assertThat(pull.get("splits").get(0).get("routineIds")).hasSize(2);
        assertThat(pull.get("splits").get(0).get("activatedAt").isNull()).isTrue();
        assertThat(pull.get("routines").get(0).get("exercises").get(0).get("targetRepsMin").asInt()).isEqualTo(6);
        assertThat(pull.get("routines").get(0).get("exercises").get(0).get("restSeconds").isNull()).isTrue();
    }

    @Test
    void theLogNamesTheToolsButNotTheData(CapturedOutput output) throws Exception {
        try (McpSyncClient client = client(connect().get("access_token").asString())) {
            client.initialize();
            ok(client, "create_routine", Map.of("name", "Nume-Secret", "exercises", List.of(exercise(bench().getId(), 3, 8))));
            failure(client, "create_routine", Map.of("name", "Nume-Secret", "exercises", List.of(exercise(UUID.randomUUID(), 3, 8))));
        }
        assertThat(output.getAll()).contains("Connector tool create_routine: ok").contains("Connector tool create_routine: refused")
                .doesNotContain("Nume-Secret");
    }

    @Test
    void aModelInALoopIsStopped() throws Exception {
        Map<String, Object> day = Map.of("name", "Zi", "exercises", List.of(exercise(bench().getId(), 3, 8)));
        Map<String, Object> week = Map.of("name", "Plan", "days", List.of(day, day, day, day, day, day, day));
        try (McpSyncClient client = client(connect().get("access_token").asString())) {
            client.initialize();
            for (int i = 0; i < 4; i++) {
                ok(client, "create_split", week);
            }
            assertThat(failure(client, "create_split", week)).contains("Too many new routines");
        }
        assertThat(count("routines")).isEqualTo(28);
    }

    // --- helpers

    private static Map<String, Object> exercise(UUID id, int sets, int reps) {
        return Map.of("exercise_id", id.toString(), "sets", sets, "reps_min", reps - 2, "reps_max", reps);
    }

    private Exercise bench() {
        return exercises.findByCreatedByUserIsNullOrCreatedByUserId(user.getId()).stream()
                .filter(e -> e.getName().equals("Bench Press")).findFirst().orElseThrow();
    }

    private void finishedWorkout(User owner, Exercise exercise, String kg, int reps) {
        WorkoutSession session = new WorkoutSession(UUID.randomUUID(), owner, null, OffsetDateTime.now().minusHours(2));
        session.addSet(exercise, 1, new BigDecimal(kg), reps, false, 2);
        session.setEndedAt(session.getStartedAt().plusMinutes(50));
        sessions.saveAndFlush(session);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, user.getId());
    }

    private McpSyncClient client(String token) {
        return McpClient.sync(HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port).endpoint("/mcp")
                .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + token)).build()).build();
    }

    private static String ok(McpSyncClient client, String tool, Map<String, Object> args) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool, args));
        String text = ((McpSchema.TextContent) result.content().getFirst()).text();
        assertThat(result.isError()).as(text).isNotEqualTo(true);
        return text;
    }

    private static String failure(McpSyncClient client, String tool, Map<String, Object> args) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool, args));
        assertThat(result.isError()).isTrue();
        return ((McpSchema.TextContent) result.content().getFirst()).text();
    }

    private static Map<String, String> request(Map<String, String> changes) {
        Map<String, String> params = new LinkedHashMap<>(Map.of(
                "response_type", "code", "client_id", ConnectorClient.CLAUDE.clientId(),
                "redirect_uri", ConnectorClient.CLAUDE.redirectUri(), "code_challenge_method", "S256",
                "code_challenge", ConnectorGrantService.challengeOf(VERIFIER), "scope", ALL, "resource", "https://odyssey.test/mcp"));
        params.putAll(changes);
        return params;
    }

    private String approve(String grant) throws Exception {
        Map<String, String> answer = answer(post("/oauth/authorize", request(Map.of("decision", "allow", "email", user.getEmail(),
                "password", PASSWORD, "grant", grant, "state", "a b&c"))));
        assertThat(answer).containsEntry("state", "a b&c").containsEntry("iss", "https://odyssey.test");
        return answer.get("code");
    }

    private HttpResponse<String> exchange(String code, String verifier) throws Exception {
        return post("/oauth/token", Map.of("grant_type", "authorization_code", "client_id", ConnectorClient.CLAUDE.clientId(),
                "redirect_uri", ConnectorClient.CLAUDE.redirectUri(), "code", code, "code_verifier", verifier,
                "resource", "https://odyssey.test/mcp"));
    }

    private HttpResponse<String> refresh(String token) throws Exception {
        return post("/oauth/token", Map.of("grant_type", "refresh_token", "client_id", ConnectorClient.CLAUDE.clientId(),
                "refresh_token", token));
    }

    private JsonNode connect() throws Exception {
        HttpResponse<String> response = exchange(approve("plans:write"), VERIFIER);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private static Map<String, String> answer(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(303);
        URI location = URI.create(response.headers().firstValue("Location").orElseThrow());
        assertThat(location.toString()).startsWith("https://claude.ai/api/mcp/auth_callback?");
        return UriComponentsBuilder.fromUri(location).build().getQueryParams().toSingleValueMap().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> URLDecoder.decode(e.getValue(), StandardCharsets.UTF_8)));
    }

    private HttpResponse<String> mcpPing(String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri("/mcp")).header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}"));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int delete(String path, String token) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private HttpResponse<String> post(String path, Map<String, String> params) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(params))).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private static String form(Map<String, String> params) {
        return params.entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
    }
}
