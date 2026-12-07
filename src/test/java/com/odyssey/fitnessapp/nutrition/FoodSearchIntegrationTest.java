package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class FoodSearchIntegrationTest {

    @MockitoBean private OpenFoodFactsClient offClient;
    @Autowired private FoodSearchService searchService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID> userIds = new ArrayList<>();
    /** Unique per run, so cached results from other tests never match. */
    private final String word = "zq" + UUID.randomUUID().toString().substring(0, 8);
    private final String barcodePrefix = "991" + Math.abs(word.hashCode() % 100000);
    private User user;

    @BeforeEach
    void setUp() {
        user = newUser();
    }

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
        jdbc.update("DELETE FROM foods WHERE source = 'off' AND barcode LIKE ?", barcodePrefix + "%");
    }

    @Test
    void customFoodsComeFirstAndProductsAreCachedWithStableIds() {
        insertCustom(user, word + " de casă");
        insertCustom(newUser(), word + " of someone else");
        when(offClient.search(word)).thenReturn(List.of(product("1", word + " Monor"), product("2", word + " Pilos")));

        FoodSearchResponse first = searchService.search(user.getId(), "  " + word.toUpperCase() + " ");
        assertThat(first.complete()).isTrue();
        assertThat(first.results()).extracting(FoodResponse::name)
                .containsExactly(word + " de casă", word + " Monor", word + " Pilos");
        assertThat(first.results()).extracting(FoodResponse::source).containsExactly("custom", "off", "off");

        // Same query again: answered from the cache, same product ids.
        FoodSearchResponse second = searchService.search(user.getId(), word);
        assertThat(second.results()).extracting(FoodResponse::id).isEqualTo(first.results().stream().map(FoodResponse::id).toList());
        verify(offClient, times(1)).search(anyString());

        // A refreshed product keeps its id.
        when(offClient.search(word + " monor")).thenReturn(List.of(product("1", word + " Monor 2%")));
        FoodSearchResponse refreshed = searchService.search(user.getId(), word + " monor");
        assertThat(refreshed.results()).extracting(FoodResponse::name).containsExactly(word + " Monor 2%");
        assertThat(refreshed.results().getFirst().id()).isEqualTo(first.results().get(1).id());
    }

    @Test
    void fallsBackToCachedProductsWhenOpenFoodFactsIsUnavailable() {
        when(offClient.search(word)).thenReturn(List.of(product("1", word + " Monor")));
        searchService.search(user.getId(), word);

        when(offClient.search(word + " mon")).thenThrow(new OffUnavailableException("down"));
        FoodSearchResponse response = searchService.search(user.getId(), word + " mon");

        assertThat(response.complete()).isFalse();
        assertThat(response.results()).extracting(FoodResponse::name).containsExactly(word + " Monor");
    }

    @Test
    void likeWildcardsInTheQueryAreLiteral() {
        insertCustom(user, word + " 100% cacao");
        insertCustom(user, word + " 1000 cacao");
        when(offClient.search(anyString())).thenReturn(List.of());

        assertThat(searchService.search(user.getId(), word + " 100%").results()).extracting(FoodResponse::name)
                .containsExactly(word + " 100% cacao");
        assertThat(searchService.search(user.getId(), word + " _000").results()).isEmpty();
    }

    @Test
    void rejectsTooShortQueries() {
        assertThatThrownBy(() -> searchService.search(user.getId(), " a ")).isInstanceOf(IllegalArgumentException.class);
    }

    private User newUser() {
        User u = userRepository.save(new User("food-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }

    private void insertCustom(User owner, String name) {
        jdbc.update("""
                INSERT INTO foods (id, source, created_by_user_id, name, kcal_per_100g, protein_per_100g, carbs_per_100g, fat_per_100g)
                VALUES (?, 'custom', ?, ?, 100, 1, 1, 1)
                """, UUID.randomUUID(), owner.getId(), name);
    }

    private OffProduct product(String barcodeSuffix, String name) {
        return new OffProduct(barcodePrefix + barcodeSuffix, name, null,
                new Nutrients(new BigDecimal("60"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE), null, null);
    }
}
