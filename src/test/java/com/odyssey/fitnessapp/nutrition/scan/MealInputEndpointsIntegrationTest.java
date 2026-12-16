package com.odyssey.fitnessapp.nutrition.scan;

import com.odyssey.fitnessapp.nutrition.OffUnavailableException;
import com.odyssey.fitnessapp.nutrition.OpenFoodFactsClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** What the phone sends over real HTTP: a multipart meal (photo and/or description), and a barcode lookup. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.auth.registration-allowlist=*", "app.meal-scan.daily-limit=10"})
class MealInputEndpointsIntegrationTest {

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        MealScanIntegrationTest.ScriptedVision scriptedVision() {
            return new MealScanIntegrationTest.ScriptedVision();
        }
    }

    @LocalServerPort private int port;
    @Autowired private MealScanIntegrationTest.ScriptedVision vision;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private OpenFoodFactsClient offClient;

    private final HttpClient http = HttpClient.newHttpClient();
    private final String email = "meal-input-" + UUID.randomUUID() + "@example.invalid";
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        vision.configured = true;
        vision.answer = () -> new ScannedMeal(List.of(new ScannedMeal.Item("ciorbă de perișoare", 350, 55, 3.5, 4, 2.5)), null);
        HttpResponse<String> registered = http.send(HttpRequest.newBuilder(uri("/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"correct-horse-1\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(registered.statusCode()).isEqualTo(201);
        token = JsonMapper.builder().build().readTree(registered.body()).path("token").asString();
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE email = ?", email);
    }

    @Test
    void aDescriptionAPhotoOrBothAsAMultipartForm() throws Exception {
        HttpResponse<String> text = postMultipart(null, "o ciorbă de perișoare, castron mare");
        assertThat(text.statusCode()).isEqualTo(200);
        assertThat(text.body()).contains("ciorbă de perișoare");
        assertThat(vision.lastInput.hasPhoto()).isFalse();
        assertThat(vision.lastInput.description()).isEqualTo("o ciorbă de perișoare, castron mare");

        assertThat(postMultipart(MealScanIntegrationTest.JPEG, "cu smântână").statusCode()).isEqualTo(200);
        assertThat(vision.lastInput.hasPhoto()).isTrue();
        assertThat(vision.lastInput.description()).isEqualTo("cu smântână");

        assertThat(postMultipart(MealScanIntegrationTest.JPEG, null).statusCode()).isEqualTo(200);
        assertThat(vision.lastInput.hasDescription()).isFalse();

        assertThat(postMultipart(null, " ").statusCode()).isEqualTo(400);
        assertThat(postMultipart("not a jpeg".getBytes(StandardCharsets.UTF_8), null).statusCode()).isEqualTo(400);
    }

    @Test
    void theOriginalJpegEndpointStillWorks() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/meals/scan"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "image/jpeg")
                .POST(HttpRequest.BodyPublishers.ofByteArray(MealScanIntegrationTest.JPEG))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(vision.lastInput.hasPhoto()).isTrue();
    }

    @Test
    void barcodeLookup() throws Exception {
        when(offClient.product(anyString())).thenReturn(new OpenFoodFactsClient.ProductLookup.NotFound());
        HttpResponse<String> unknown = get("/api/foods/barcode/5940000000001");
        assertThat(unknown.statusCode()).isEqualTo(200);
        assertThat(unknown.body()).contains("\"status\":\"not_found\"");

        assertThat(get("/api/foods/barcode/abc").statusCode()).isEqualTo(400);

        when(offClient.product(anyString())).thenThrow(new OffUnavailableException("down"));
        assertThat(get("/api/foods/barcode/5940000000002").statusCode()).isEqualTo(503);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postMultipart(byte[] photo, String description) throws Exception {
        String boundary = "----odyssey" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (photo != null) {
            body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"meal.jpg\"\r\n"
                    + "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.writeBytes(photo);
            body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        if (description != null) {
            body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"description\"\r\n"
                    + "Content-Type: text/plain; charset=UTF-8\r\n\r\n" + description + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return http.send(HttpRequest.newBuilder(uri("/api/meals/scan"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
