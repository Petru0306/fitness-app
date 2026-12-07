package com.odyssey.fitnessapp.nutrition;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.startsWith;

class OpenFoodFactsClientTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://off.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final AtomicLong nanos = new AtomicLong();

    private OpenFoodFactsClient client(int maxPerMinute) {
        return new OpenFoodFactsClient(builder.build(), JsonMapper.builder().build(),
                new RequestBudget(maxPerMinute, nanos::get));
    }

    @Test
    void returnsOnlyUsableProductsInOrder() {
        server.expect(requestTo(startsWith("https://off.test/search")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("q", "iaurt%20grecesc"))
                .andRespond(withSuccess("""
                        {"hits":[
                          {"code":"2","product_name":"B","nutriments":{"energy-kcal_100g":1,"fat_100g":0,"carbohydrates_100g":0,"proteins_100g":0}},
                          {"code":"3","product_name":"incomplete","nutriments":{"energy-kcal_100g":1}},
                          {"code":"1","product_name":"A","nutriments":{"energy-kcal_100g":1,"fat_100g":0,"carbohydrates_100g":0,"proteins_100g":0}}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client(10).search("iaurt grecesc")).extracting(OffProduct::barcode).containsExactly("2", "1");
        server.verify();
    }

    @Test
    void anyFailureIsReportedAsUnavailable() {
        server.expect(requestTo(startsWith("https://off.test/search"))).andRespond(withServerError());
        server.expect(requestTo(startsWith("https://off.test/search"))).andRespond(withSuccess("<html>", MediaType.TEXT_HTML));
        server.expect(requestTo(startsWith("https://off.test/search"))).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        OpenFoodFactsClient client = client(10);

        assertThatThrownBy(() -> client.search("x")).isInstanceOf(OffUnavailableException.class);
        assertThatThrownBy(() -> client.search("x")).isInstanceOf(OffUnavailableException.class);
        assertThatThrownBy(() -> client.search("x")).isInstanceOf(OffUnavailableException.class);
    }

    @Test
    void staysWithinTheRequestBudget() {
        server.expect(requestTo(startsWith("https://off.test/search"))).andRespond(withSuccess("{\"hits\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://off.test/search"))).andRespond(withSuccess("{\"hits\":[]}", MediaType.APPLICATION_JSON));
        OpenFoodFactsClient client = client(1);

        assertThat(client.search("x")).isEmpty();
        assertThatThrownBy(() -> client.search("x")).isInstanceOf(OffUnavailableException.class);

        nanos.addAndGet(60_000_000_000L);
        assertThat(client.search("x")).isEmpty();
        server.verify();
    }
}
