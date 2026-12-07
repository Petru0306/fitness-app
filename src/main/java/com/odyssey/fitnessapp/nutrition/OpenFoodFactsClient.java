package com.odyssey.fitnessapp.nutrition;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Product search on Open Food Facts (search-a-licious, https://search.openfoodfacts.org).
 * Free and keyless; their terms ask for a User-Agent naming the app, and for reasonable volume
 * (see {@link RequestBudget}). Every failure surfaces as {@link OffUnavailableException}, so
 * callers can fall back to the foods already cached locally.
 */
@Component
public class OpenFoodFactsClient {

    static final int PAGE_SIZE = 25;
    private static final String FIELDS =
            "code,product_name,product_name_ro,product_name_en,brands,nutriments,serving_size,serving_quantity";

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final RequestBudget budget;

    @Autowired
    public OpenFoodFactsClient(@Value("${app.off.search-url}") String searchUrl,
                               @Value("${app.off.user-agent}") String userAgent,
                               @Value("${app.off.timeout}") Duration timeout,
                               @Value("${app.off.max-requests-per-minute}") int maxRequestsPerMinute,
                               JsonMapper jsonMapper) {
        this(RestClient.builder()
                        .baseUrl(searchUrl)
                        .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                        .requestFactory(requestFactory(timeout))
                        .build(),
                jsonMapper, new RequestBudget(maxRequestsPerMinute, System::nanoTime));
    }

    OpenFoodFactsClient(RestClient restClient, JsonMapper jsonMapper, RequestBudget budget) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
        this.budget = budget;
    }

    private static JdkClientHttpRequestFactory requestFactory(Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return factory;
    }

    /** Usable products matching {@code query}, best match first. */
    public List<OffProduct> search(String query) {
        if (!budget.tryAcquire()) {
            throw new OffUnavailableException("Open Food Facts request budget exhausted");
        }
        String body;
        try {
            body = restClient.get()
                    .uri("/search?q={q}&page_size={size}&langs={langs}&fields={fields}", query, PAGE_SIZE, "ro,en", FIELDS)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw new OffUnavailableException("Open Food Facts search failed", e);
        }
        try {
            JsonNode hits = jsonMapper.readTree(body == null ? "" : body).path("hits");
            if (!hits.isArray()) {
                throw new OffUnavailableException("Open Food Facts returned no hit list");
            }
            List<OffProduct> products = new ArrayList<>();
            for (JsonNode hit : hits) {
                OffProduct.parse(hit).ifPresent(products::add);
            }
            return products;
        } catch (JacksonException e) {
            throw new OffUnavailableException("Open Food Facts returned invalid JSON", e);
        }
    }
}
