package com.odyssey.fitnessapp.exercise;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.sync.SyncExercise;
import com.odyssey.fitnessapp.sync.SyncItemResult;
import com.odyssey.fitnessapp.sync.SyncPullResponse;
import com.odyssey.fitnessapp.sync.SyncPushRequest;
import com.odyssey.fitnessapp.sync.SyncService;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The seeded exercise library (V18/V19), its content in pulls, and the public media endpoint over HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ExerciseLibraryIntegrationTest {

    private static final Path MEDIA;
    private static final byte[] FRAME = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3, (byte) 0xFF, (byte) 0xD9};

    static {
        try {
            MEDIA = Files.createTempDirectory("fitness-exercise-media-test");
            Path squat = Files.createDirectories(MEDIA.resolve("free-exercise-db/Barbell_Squat"));
            Files.write(squat.resolve("0.jpg"), FRAME);
            // Next to the media directory, never inside it: must not be reachable through the endpoint.
            Files.writeString(MEDIA.getParent().resolve(MEDIA.getFileName() + "-secret.txt"), "secret");
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void mediaDirectory(DynamicPropertyRegistry registry) {
        registry.add("app.exercise-media.dir", MEDIA::toString);
    }

    @LocalServerPort private int port;
    @Autowired private SyncService syncService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<UUID> userIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> {
            jdbc.update("DELETE FROM exercises WHERE created_by_user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        });
    }

    @Test
    void libraryIsSeededOnceWithContentAndTheOriginalExercisesKeepTheirIdentity() {
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM exercises WHERE source = 'free-exercise-db' AND created_by_user_id IS NULL",
                Integer.class)).isEqualTo(880);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM (SELECT lower(name) FROM exercises WHERE created_by_user_id IS NULL
                                      GROUP BY lower(name) HAVING count(*) > 1) d
                """, Integer.class)).as("no duplicate predefined names").isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM exercises WHERE created_by_user_id IS NULL AND source IS NULL", Integer.class))
                .as("every predefined exercise has content, the V3 ones included").isZero();

        // V3's "Squat" kept its name (and id: V19 updates it in place) and got the dataset's content.
        var squat = jdbc.queryForMap("""
                SELECT e.external_id, e.equipment, mg.name AS grp, array_length(e.media_frames, 1) AS frames,
                       array_length(e.instructions, 1) AS steps, e.media_thumbnail
                FROM exercises e JOIN muscle_groups mg ON mg.id = e.muscle_group_id
                WHERE e.name = 'Squat' AND e.created_by_user_id IS NULL
                """);
        assertThat(squat).containsEntry("external_id", "Barbell_Squat")
                .containsEntry("equipment", "barbell")
                .containsEntry("grp", "legs")
                .containsEntry("frames", 2)
                .containsEntry("media_thumbnail", "free-exercise-db/Barbell_Squat/thumb.jpg");
        assertThat((Integer) squat.get("steps")).isPositive();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM exercises WHERE created_by_user_id IS NULL AND external_id = 'Barbell_Squat'",
                Integer.class)).as("the dataset's own copy is not added a second time").isEqualTo(1);
    }

    @Test
    void pullCarriesLibraryContentAndCustomExercisesStillSyncWithoutIt() throws Exception {
        User user = newUser();
        UUID custom = UUID.randomUUID();
        UUID chest = jdbc.queryForObject("SELECT id FROM muscle_groups WHERE name = 'chest'", UUID.class);
        OffsetDateTime t0 = OffsetDateTime.now().minusMinutes(5).truncatedTo(ChronoUnit.MICROS);
        SyncItemResult result = syncService.push(user, new SyncPushRequest(
                List.of(new SyncExercise(custom, "My Fly", chest, true, t0)),
                null, null, null, null, null, null, null, null, null)).results().getFirst();
        assertThat(result.status()).isEqualTo(SyncItemResult.Status.APPLIED);

        SyncPullResponse pull = syncService.pull(user.getId(), null);
        assertThat(pull.muscleGroups()).extracting(MuscleGroupResponse::name).contains("neck");

        SyncExercise mine = pull.exercises().stream().filter(e -> e.id().equals(custom)).findFirst().orElseThrow();
        assertThat(mine.content()).isNull();

        SyncExercise bench = pull.exercises().stream()
                .filter(e -> e.name().equals("Bench Press") && !e.custom()).findFirst().orElseThrow();
        ExerciseContentResponse content = bench.content();
        assertThat(content.primaryMuscles()).containsExactly("chest");
        assertThat(content.secondaryMuscles()).contains("triceps");
        assertThat(content.level()).isEqualTo("beginner");
        assertThat(content.instructions()).isNotEmpty().allSatisfy(step -> assertThat(step).doesNotContain("\n"));
        assertThat(content.mediaFrames()).containsExactly(
                "free-exercise-db/Barbell_Bench_Press_-_Medium_Grip/0.jpg",
                "free-exercise-db/Barbell_Bench_Press_-_Medium_Grip/1.jpg");

        // The wire shape the phone parses.
        JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(bench));
        assertThat(json.path("content").path("mediaThumbnail").asString())
                .isEqualTo("free-exercise-db/Barbell_Bench_Press_-_Medium_Grip/thumb.jpg");
        assertThat(json.path("content").path("force").asString()).isEqualTo("push");

        // A push that echoes content back (as a pulled DTO would) is still only a name/group change.
        SyncItemResult echo = syncService.push(user, new SyncPushRequest(
                List.of(new SyncExercise(custom, "My Cable Fly", chest, true, t0.plusMinutes(1), content)),
                null, null, null, null, null, null, null, null, null)).results().getFirst();
        assertThat(echo.status()).isEqualTo(SyncItemResult.Status.APPLIED);
        assertThat(jdbc.queryForObject("SELECT source IS NULL AND cardinality(media_frames) = 0 FROM exercises WHERE id = ?",
                Boolean.class, custom)).isTrue();
    }

    @Test
    void mediaIsServedWithoutAuthenticationButOnlyFromTheMediaDirectory() throws Exception {
        HttpResponse<byte[]> frame = get("/api/exercise-media/free-exercise-db/Barbell_Squat/0.jpg");
        assertThat(frame.statusCode()).isEqualTo(200);
        assertThat(frame.body()).isEqualTo(FRAME);
        assertThat(frame.headers().firstValue("Content-Type")).hasValue("image/jpeg");
        assertThat(frame.headers().firstValue("Cache-Control").orElseThrow()).contains("public").contains("max-age=");

        assertThat(get("/api/exercise-media/free-exercise-db/Barbell_Squat/1.jpg").statusCode()).isEqualTo(404);
        String outside = MEDIA.getFileName() + "-secret.txt";
        assertThat(get("/api/exercise-media/../" + outside).statusCode()).isNotEqualTo(200);
        assertThat(get("/api/exercise-media/%2e%2e/" + outside).statusCode()).isNotEqualTo(200);
        assertThat(get("/api/exercise-media/..%2f" + outside).statusCode()).isNotEqualTo(200);

        // Everything else still needs a token.
        assertThat(get("/api/exercises").statusCode()).isIn(401, 403);
    }

    private HttpResponse<byte[]> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private User newUser() {
        User u = userRepository.save(new User("library-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }
}
