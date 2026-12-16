package com.odyssey.fitnessapp.nutrition.scan;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.common.PayloadTooLargeException;
import com.odyssey.fitnessapp.common.ServiceUnavailableException;
import com.odyssey.fitnessapp.common.TooManyRequestsException;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The scan flow on the real database, with a scripted vision model instead of the Claude API. */
@SpringBootTest
class MealScanIntegrationTest {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @DynamicPropertySource
    static void limits(DynamicPropertyRegistry registry) {
        registry.add("app.meal-scan.daily-limit", () -> "3");
        registry.add("app.meal-scan.max-bytes", () -> "1000");
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        ScriptedVision scriptedVision() {
            return new ScriptedVision();
        }
    }

    static class ScriptedVision implements MealVision {
        volatile boolean configured = true;
        volatile Supplier<ScannedMeal> answer = () -> new ScannedMeal(List.of(), null);
        final AtomicInteger calls = new AtomicInteger();
        volatile MealInput lastInput;

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public ScannedMeal estimate(MealInput input) {
            calls.incrementAndGet();
            lastInput = input;
            return answer.get();
        }
    }

    @Autowired private MealScanService service;
    @Autowired private ScriptedVision vision;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID> userIds = new ArrayList<>();
    private User user;

    @BeforeEach
    void setUp() {
        vision.configured = true;
        vision.answer = () -> new ScannedMeal(List.of(), null);
        vision.calls.set(0);
        user = newUser();
    }

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @Test
    void estimatesAreCleanedToTheFoodLogLimits() {
        vision.answer = () -> new ScannedMeal(List.of(
                new ScannedMeal.Item("  orez alb fiert ", 180.456, 130.004, 2.7, 28.2, 0.3),
                new ScannedMeal.Item("ulei", 6000, 1200, -1, 0, 120),
                new ScannedMeal.Item(" ", 100, 100, 1, 1, 1),
                new ScannedMeal.Item("nimic", 0, 100, 1, 1, 1),
                new ScannedMeal.Item("NaN", Double.NaN, 100, 1, 1, 1)), "  Porția de orez e greu de estimat. ");

        MealScanResponse response = service.scan(user.getId(), new ByteArrayInputStream(JPEG));

        assertThat(response.foods()).containsExactly(
                new MealScanResponse.Food("orez alb fiert", new BigDecimal("180.46"), new BigDecimal("130.00"),
                        new BigDecimal("2.70"), new BigDecimal("28.20"), new BigDecimal("0.30")),
                new MealScanResponse.Food("ulei", new BigDecimal("5000.00"), new BigDecimal("1000.00"),
                        new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("100.00")));
        assertThat(response.note()).isEqualTo("Porția de orez e greu de estimat.");
        assertThat(response.remainingToday()).isEqualTo(2);
    }

    @Test
    void theDailyLimitHoldsUnderParallelRequestsAndIsPerAccount() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                tasks.add(() -> {
                    try {
                        service.scan(user.getId(), new ByteArrayInputStream(JPEG));
                        return true;
                    } catch (TooManyRequestsException e) {
                        return false;
                    }
                });
            }
            int succeeded = 0;
            for (Future<Boolean> f : pool.invokeAll(tasks)) if (f.get()) succeeded++;
            assertThat(succeeded).isEqualTo(3);
        } finally {
            pool.shutdown();
        }
        assertThat(vision.calls.get()).isEqualTo(3);
        assertThat(service.status(user.getId()).remainingToday()).isZero();

        User other = newUser();
        assertThat(service.scan(other.getId(), new ByteArrayInputStream(JPEG)).remainingToday()).isEqualTo(2);
    }

    @Test
    void aFailedScanOrABadPhotoDoesNotUseTheAllowance() {
        vision.answer = () -> {
            throw new MealVisionUnavailableException("down", null);
        };
        assertThatThrownBy(() -> service.scan(user.getId(), new ByteArrayInputStream(JPEG)))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> service.scan(user.getId(), new ByteArrayInputStream("not a jpeg".getBytes())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.scan(user.getId(), new ByteArrayInputStream(bigJpeg())))
                .isInstanceOf(PayloadTooLargeException.class);
        assertThat(vision.calls.get()).isEqualTo(1);

        MealScanStatus status = service.status(user.getId());
        assertThat(status.enabled()).isTrue();
        assertThat(status.dailyLimit()).isEqualTo(3);
        assertThat(status.remainingToday()).isEqualTo(3);
    }

    @Test
    void aDescriptionAloneOrWithAPhotoIsEstimatedAndCounted() {
        vision.answer = () -> new ScannedMeal(List.of(new ScannedMeal.Item("ouă ochiuri", 120, 196, 13.6, 0.8, 15.3)), null);

        MealScanResponse text = service.estimate(user.getId(), null, "  2 ouă ochiuri în unt ");
        assertThat(text.foods()).extracting(MealScanResponse.Food::name).containsExactly("ouă ochiuri");
        assertThat(vision.lastInput.hasPhoto()).isFalse();
        assertThat(vision.lastInput.description()).isEqualTo("2 ouă ochiuri în unt");

        MealScanResponse both = service.estimate(user.getId(), new ByteArrayInputStream(JPEG), "fără sos");
        assertThat(vision.lastInput.hasPhoto()).isTrue();
        assertThat(vision.lastInput.description()).isEqualTo("fără sos");
        assertThat(both.remainingToday()).isEqualTo(1);
    }

    @Test
    void anEmptyOrTooLongRequestIsRejectedWithoutUsingTheAllowance() {
        assertThatThrownBy(() -> service.estimate(user.getId(), null, "   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.estimate(user.getId(), null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.estimate(user.getId(), null, "a".repeat(MealScanService.MAX_DESCRIPTION_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(vision.calls.get()).isZero();
        assertThat(service.status(user.getId()).remainingToday()).isEqualTo(3);
    }

    @Test
    void withoutAConfiguredModelScanningIsUnavailable() {
        vision.configured = false;
        assertThat(service.status(user.getId()).enabled()).isFalse();
        assertThatThrownBy(() -> service.scan(user.getId(), new ByteArrayInputStream(JPEG)))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThat(vision.calls.get()).isZero();
    }

    private static byte[] bigJpeg() {
        byte[] b = new byte[1001];
        System.arraycopy(JPEG, 0, b, 0, JPEG.length);
        return b;
    }

    private User newUser() {
        User u = userRepository.save(new User("scan-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }
}
