package com.odyssey.fitnessapp.nutrition;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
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
    void looksUpAProductByBarcode() {
        server.expect(requestTo(startsWith("https://off.test/api/v2/product/5941234567890")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"code":"5941234567890","status":1,"product":{"code":"5941234567890","product_name":"Lapte","brands":"Zuzu",
                          "nutriments":{"energy-kcal_100g":49,"fat_100g":1.5,"carbohydrates_100g":4.7,"proteins_100g":3.2}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://off.test/api/v2/product/5941234567891")))
                .andRespond(withSuccess("""
                        {"code":"5941234567891","status":1,"product":{"code":"5941234567891","product_name":"Napolitane","brands":"xx:Joe","nutriments":{}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://off.test/api/v2/product/5941234567892")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"5941234567892\",\"status\":0,\"status_verbose\":\"product not found\"}"));
        server.expect(requestTo(startsWith("https://off.test/api/v2/product/5941234567893"))).andRespond(withServerError());
        OpenFoodFactsClient client = client(10);

        var found = (OpenFoodFactsClient.ProductLookup.Found) client.product("5941234567890");
        assertThat(found.product().name()).isEqualTo("Lapte");
        assertThat(found.product().brand()).isEqualTo("Zuzu");
        assertThat(client.product("5941234567891")).isEqualTo(new OpenFoodFactsClient.ProductLookup.Incomplete("Napolitane", "Joe"));
        assertThat(client.product("5941234567892")).isEqualTo(new OpenFoodFactsClient.ProductLookup.NotFound());
        assertThatThrownBy(() -> client.product("5941234567893")).isInstanceOf(OffUnavailableException.class);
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
