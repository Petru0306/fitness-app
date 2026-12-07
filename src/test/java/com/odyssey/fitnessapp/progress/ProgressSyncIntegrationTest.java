package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.common.ConflictException;
import com.odyssey.fitnessapp.common.PayloadTooLargeException;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.sync.SyncDeletion;
import com.odyssey.fitnessapp.sync.SyncItemResult;
import com.odyssey.fitnessapp.sync.SyncItemResult.Status;
import com.odyssey.fitnessapp.sync.SyncMeasurement;
import com.odyssey.fitnessapp.sync.SyncMeasurementType;
import com.odyssey.fitnessapp.sync.SyncPhoto;
import com.odyssey.fitnessapp.sync.SyncPullResponse;
import com.odyssey.fitnessapp.sync.SyncPushRequest;
import com.odyssey.fitnessapp.sync.SyncService;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Measurements and progress photos through sync and the photo content service, on the real database. */
@SpringBootTest
class ProgressSyncIntegrationTest {

    private static final Path PHOTOS;

    static {
        try {
            PHOTOS = Files.createTempDirectory("fitness-photos-test");
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void photoDirectory(DynamicPropertyRegistry registry) {
        registry.add("app.photos.dir", PHOTOS::toString);
        registry.add("app.photos.max-bytes", () -> "1000");
    }

    @Autowired private SyncService syncService;
    @Autowired private PhotoContentService photos;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper jsonMapper;

    private final List<UUID> userIds = new ArrayList<>();
    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);
    private User user;
    private OffsetDateTime t0;

    @BeforeEach
    void setUp() {
        user = newUser();
        t0 = OffsetDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MICROS);
    }

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @Test
    void measurementsInCustomAndPredefinedTypesRoundTripExactly() {
        SyncPullResponse first = syncService.pull(user.getId(), null);
        assertThat(first.measurementTypes()).extracting(SyncMeasurementType::name).contains("waist", "body_fat");
        assertThat(first.measurementTypes()).allSatisfy(t -> assertThat(t.custom()).isFalse());
        UUID waist = typeId(first, "waist");

        UUID wrist = UUID.randomUUID();
        UUID inWaist = UUID.randomUUID();
        UUID inWrist = UUID.randomUUID();
        // 33.27 in = 84.5058 cm: needs all 4 decimals to come back as 33.27 in.
        SyncPushRequest push = push(List.of(new SyncMeasurementType(wrist, "Încheietura", "length", true, t0)),
                List.of(new SyncMeasurement(inWaist, waist, today, new BigDecimal("84.5058"), t0),
                        new SyncMeasurement(inWrist, wrist, today, new BigDecimal("17.5"), t0)),
                null, null);
        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);

        SyncPullResponse pull = syncService.pull(user.getId(), first.cursor());
        assertThat(pull.measurementTypes()).singleElement().satisfies(t -> {
            assertThat(t.id()).isEqualTo(wrist);
            assertThat(t.custom()).isTrue();
        });
        assertThat(pull.measurements()).extracting(SyncMeasurement::id, SyncMeasurement::value)
                .anySatisfy(tuple -> assertThat(tuple.toList()).containsExactly(inWaist, new BigDecimal("84.5058")));
    }

    @Test
    void valuesMustFitTheirTypeAndTypesTheirOwner() {
        SyncPullResponse first = syncService.pull(user.getId(), null);
        UUID bodyFat = typeId(first, "body_fat");
        UUID waist = typeId(first, "waist");
        User bob = newUser();
        UUID bobsType = UUID.randomUUID();
        syncService.push(bob, push(List.of(new SyncMeasurementType(bobsType, "Bob's", "length", true, t0)), null, null, null));

        SyncPushRequest push = push(List.of(new SyncMeasurementType(waist, "hijacked", "length", true, t0.plusMinutes(1))),
                List.of(new SyncMeasurement(UUID.randomUUID(), bodyFat, today, new BigDecimal("80"), t0),
                        new SyncMeasurement(UUID.randomUUID(), bobsType, today, new BigDecimal("20"), t0),
                        new SyncMeasurement(UUID.randomUUID(), UUID.randomUUID(), today, new BigDecimal("20"), t0),
                        new SyncMeasurement(UUID.randomUUID(), bodyFat, today, new BigDecimal("18.5"), t0)),
                null, null);

        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status)
                .containsExactly(Status.REJECTED, Status.REJECTED, Status.REJECTED, Status.REJECTED, Status.APPLIED);
        assertThat(jdbc.queryForObject("SELECT name FROM measurement_types WHERE id = ?", String.class, waist)).isEqualTo("waist");
    }

    @Test
    void deletingACustomTypeTakesItsMeasurementsAlong() {
        UUID type = UUID.randomUUID();
        UUID measurement = UUID.randomUUID();
        syncService.push(user, push(List.of(new SyncMeasurementType(type, "Gât jos", "length", true, t0)),
                List.of(new SyncMeasurement(measurement, type, today, new BigDecimal("40"), t0)), null, null));
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        assertThat(syncService.push(user, push(null, null, null,
                List.of(new SyncDeletion("measurement_type", type, t0.plusMinutes(1))))).results())
                .extracting(SyncItemResult::status).containsExactly(Status.APPLIED);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM body_measurements WHERE id = ?", Long.class, measurement)).isZero();
        assertThat(syncService.pull(user.getId(), cursor).deletions()).extracting(SyncDeletion::entityType)
                .containsExactly("measurement_type");
    }

    @Test
    void aPhotoIsSyncedThenUploadedOnceAndDeletedWithItsFile() throws IOException {
        UUID photoId = UUID.randomUUID();
        assertThat(syncService.push(user, push(null, null,
                List.of(new SyncPhoto(photoId, today, "front", t0, true)), null)).results())
                .extracting(SyncItemResult::status).containsExactly(Status.APPLIED);
        assertThat(syncService.pull(user.getId(), null).photos()).singleElement().satisfies(p -> assertThat(p.hasContent()).isEqualTo(false));
        // Another device already pulled past the metadata...
        jdbc.update("UPDATE progress_photos SET updated_at = now() - interval '1 hour' WHERE id = ?", photoId);
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();
        assertThat(syncService.pull(user.getId(), cursor).photos()).isEmpty();

        byte[] jpeg = jpeg(500, (byte) 1);
        photos.upload(user.getId(), photoId, new ByteArrayInputStream(jpeg));
        photos.upload(user.getId(), photoId, new ByteArrayInputStream(jpeg)); // same picture again: fine

        // ...so the upload must bring the photo back into its incremental pull, now downloadable.
        assertThat(syncService.pull(user.getId(), cursor).photos())
                .singleElement().satisfies(p -> assertThat(p.hasContent()).isEqualTo(true));
        PhotoContentService.Content content = photos.download(user.getId(), photoId);
        assertThat(Files.readAllBytes(content.path())).isEqualTo(jpeg);

        assertThatThrownBy(() -> photos.upload(user.getId(), photoId, new ByteArrayInputStream(jpeg(500, (byte) 2))))
                .isInstanceOf(ConflictException.class);
        User bob = newUser();
        assertThatThrownBy(() -> photos.download(bob.getId(), photoId)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> photos.upload(bob.getId(), photoId, new ByteArrayInputStream(jpeg)))
                .isInstanceOf(ResourceNotFoundException.class);

        syncService.push(user, push(null, null, null, List.of(new SyncDeletion("photo", photoId, t0.plusMinutes(1)))));
        assertThat(Files.exists(content.path())).isFalse();
        assertThatThrownBy(() -> photos.download(user.getId(), photoId)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aPushAsThePhoneSendsItParses() {
        // The phone omits server-set fields (hasContent) and sends values as JSON numbers.
        String json = """
                {"measurementTypes":[{"id":"%s","name":"Încheietura","unit":"length","custom":true,"modifiedAt":"2026-12-01T10:00:00Z"}],
                 "photos":[{"id":"%s","takenOn":"2026-12-01","pose":"front","modifiedAt":"2026-12-01T10:00:00Z"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID());

        SyncPushRequest request = jsonMapper.readValue(json, SyncPushRequest.class);

        assertThat(request.photosOrEmpty()).singleElement().satisfies(p -> assertThat(p.hasContent()).isNull());
        assertThat(syncService.push(user, request).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);
    }

    @Test
    void onlyReasonablySizedJpegsAreAccepted() {
        UUID photoId = UUID.randomUUID();
        syncService.push(user, push(null, null, List.of(new SyncPhoto(photoId, today, "side", t0, false)), null));

        assertThatThrownBy(() -> photos.upload(user.getId(), photoId, new ByteArrayInputStream("GIF89a....".getBytes())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> photos.upload(user.getId(), photoId, new ByteArrayInputStream(jpeg(1001, (byte) 0))))
                .isInstanceOf(PayloadTooLargeException.class);
        assertThat(jdbc.queryForObject("SELECT content_sha256 FROM progress_photos WHERE id = ?", String.class, photoId)).isNull();
    }

    // ------------------------------------------------------------------ helpers

    private User newUser() {
        User u = userRepository.save(new User("progress-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }

    private static SyncPushRequest push(List<SyncMeasurementType> types, List<SyncMeasurement> measurements,
                                        List<SyncPhoto> photos, List<SyncDeletion> deletions) {
        return new SyncPushRequest(null, null, null, null, null, null, types, measurements, photos, deletions);
    }

    private static UUID typeId(SyncPullResponse pull, String name) {
        return pull.measurementTypes().stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow().id();
    }

    private static byte[] jpeg(int size, byte fill) {
        byte[] bytes = new byte[size];
        Arrays.fill(bytes, fill);
        bytes[0] = (byte) 0xFF;
        bytes[1] = (byte) 0xD8;
        bytes[2] = (byte) 0xFF;
        return bytes;
    }
}
