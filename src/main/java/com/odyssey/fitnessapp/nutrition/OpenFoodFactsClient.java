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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Product search on Open Food Facts (search-a-licious, https://search.openfoodfacts.org) and
 * product lookup by barcode (the product API, https://world.openfoodfacts.org/api/v2).
 * Free and keyless; their terms ask for a User-Agent naming the app, and for reasonable volume
 * (see {@link RequestBudget}). Every failure surfaces as {@link OffUnavailableException}, so
 * callers can fall back to the foods already cached locally.
 */
@Component
public class OpenFoodFactsClient {

    static final int PAGE_SIZE = 25;
    private static final String FIELDS =
            "code,product_name,product_name_ro,product_name_en,brands,nutriments,serving_size,serving_quantity";

    /** What the product API knows about a barcode. */
    public sealed interface ProductLookup {
        /** A product with everything needed to log it. */
        record Found(OffProduct product) implements ProductLookup {
        }

        /** The product exists but lacks energy or a macro; its name (may be null) helps the user create it. */
        record Incomplete(String name, String brand) implements ProductLookup {
        }

        record NotFound() implements ProductLookup {
        }
    }

    private final RestClient restClient;
    private final RestClient productClient;
    private final JsonMapper jsonMapper;
    private final RequestBudget budget;

    @Autowired
    public OpenFoodFactsClient(@Value("${app.off.search-url}") String searchUrl,
                               @Value("${app.off.product-url}") String productUrl,
                               @Value("${app.off.user-agent}") String userAgent,
                               @Value("${app.off.timeout}") Duration timeout,
                               @Value("${app.off.max-requests-per-minute}") int maxRequestsPerMinute,
                               JsonMapper jsonMapper) {
        this(client(searchUrl, userAgent, timeout), client(productUrl, userAgent, timeout),
                jsonMapper, new RequestBudget(maxRequestsPerMinute, System::nanoTime));
    }

    /** One client for both APIs (tests). */
    OpenFoodFactsClient(RestClient restClient, JsonMapper jsonMapper, RequestBudget budget) {
        this(restClient, restClient, jsonMapper, budget);
    }

    OpenFoodFactsClient(RestClient restClient, RestClient productClient, JsonMapper jsonMapper, RequestBudget budget) {
        this.restClient = restClient;
        this.productClient = productClient;
        this.jsonMapper = jsonMapper;
        this.budget = budget;
    }

    private static RestClient client(String baseUrl, String userAgent, Duration timeout) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .requestFactory(requestFactory(timeout))
                .build();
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

    /** The product with this barcode (digits only, already validated by the caller). */
    public ProductLookup product(String barcode) {
        if (!budget.tryAcquire()) {
            throw new OffUnavailableException("Open Food Facts request budget exhausted");
        }
        String body;
        try {
            body = productClient.get()
                    .uri("/api/v2/product/{code}?fields={fields}", barcode, FIELDS)
                    .exchange((request, response) -> {
                        // An unknown barcode is a 404 with a JSON body ("status": 0), not a failure.
                        if (response.getStatusCode().value() == 404) return null;
                        if (response.getStatusCode().isError()) {
                            throw new OffUnavailableException("Open Food Facts product lookup failed: " + response.getStatusCode());
                        }
                        return new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
        } catch (RestClientException e) {
            throw new OffUnavailableException("Open Food Facts product lookup failed", e);
        }
        if (body == null) return new ProductLookup.NotFound();
        try {
            JsonNode root = jsonMapper.readTree(body);
            JsonNode product = root.path("product");
            if (root.path("status").asInt(0) != 1 || !product.isObject()) return new ProductLookup.NotFound();
            return OffProduct.parse(product)
                    .<ProductLookup>map(ProductLookup.Found::new)
                    .orElseGet(() -> new ProductLookup.Incomplete(OffProduct.nameOf(product), OffProduct.brandOf(product)));
        } catch (JacksonException e) {
            throw new OffUnavailableException("Open Food Facts returned invalid JSON", e);
        }
    }
}
