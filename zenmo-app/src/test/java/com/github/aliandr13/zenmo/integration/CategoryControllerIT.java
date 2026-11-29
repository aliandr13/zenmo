package com.github.aliandr13.zenmo.integration;

import com.github.aliandr13.zenmo.auth.dto.LoginRequest;
import com.github.aliandr13.zenmo.auth.dto.RegisterRequest;
import com.github.aliandr13.zenmo.auth.dto.TokensResponse;
import com.github.aliandr13.zenmo.category.dto.CategoryRequest;
import com.github.aliandr13.zenmo.category.dto.CategoryResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CategoryControllerIT {

    @LocalServerPort
    private int port;

    private final RestClient client = IntegrationTestRestClient.create();

    private String base() {
        return "http://localhost:" + port;
    }

    private String loginAndGetToken() {
        String email = "cat-" + UUID.randomUUID() + "@example.com";
        client.post()
                .uri(base() + "/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new RegisterRequest(email, "password123"))
                .retrieve()
                .toBodilessEntity();
        TokensResponse tokens = client.post()
                .uri(base() + "/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginRequest(email, "password123"))
                .retrieve()
                .body(TokensResponse.class);
        return tokens.accessToken();
    }

    private CategoryResponse create(String token, CategoryRequest request) {
        return client.post()
                .uri(base() + "/api/categories")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(request)
                .retrieve()
                .body(CategoryResponse.class);
    }

    private CategoryResponse update(String token, UUID id, CategoryRequest request) {
        return client.put()
                .uri(base() + "/api/categories/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(request)
                .retrieve()
                .body(CategoryResponse.class);
    }

    private CategoryResponse get(String token, UUID id) {
        return client.get()
                .uri(base() + "/api/categories/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(CategoryResponse.class);
    }

    @Test
    void createAndUpdateAcceptOwnParent() {
        String token = loginAndGetToken();
        CategoryResponse parent = create(token, new CategoryRequest("Food", null, null));

        CategoryResponse child = create(token, new CategoryRequest("Groceries", parent.id(), null));
        assertThat(child.parentId()).isEqualTo(parent.id());

        CategoryResponse other = create(token, new CategoryRequest("Dining", null, null));
        CategoryResponse moved = update(token, other.id(), new CategoryRequest("Dining", parent.id(), null));
        assertThat(moved.parentId()).isEqualTo(parent.id());
    }

    @Test
    void createTrimsNameAndRejectsWhitespaceVariant() {
        String token = loginAndGetToken();

        CategoryResponse created = create(token, new CategoryRequest(" Food ", null, null));
        assertThat(created.name()).isEqualTo("Food");
        assertThat(get(token, created.id()).name()).isEqualTo("Food");

        assertThatThrownBy(() -> create(token, new CategoryRequest("food ", null, null)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    @Test
    void createRejectsParentOwnedByAnotherUser() {
        String tokenB = loginAndGetToken();
        CategoryResponse foreign = create(tokenB, new CategoryRequest("B Food", null, null));
        String tokenA = loginAndGetToken();

        assertThatThrownBy(() -> create(tokenA, new CategoryRequest("A Food", foreign.id(), null)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    @Test
    void updateRejectsParentOwnedByAnotherUser() {
        String tokenB = loginAndGetToken();
        CategoryResponse foreign = create(tokenB, new CategoryRequest("B Food", null, null));
        String tokenA = loginAndGetToken();
        CategoryResponse own = create(tokenA, new CategoryRequest("A Food", null, null));

        assertThatThrownBy(() -> update(tokenA, own.id(), new CategoryRequest("A Food", foreign.id(), null)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        assertThat(get(tokenA, own.id()).parentId()).isNull();
    }

    @Test
    void createAndUpdateRejectUnknownParent() {
        String token = loginAndGetToken();
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> create(token, new CategoryRequest("Food", unknown, null)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);

        CategoryResponse own = create(token, new CategoryRequest("Food", null, null));
        assertThatThrownBy(() -> update(token, own.id(), new CategoryRequest("Food", unknown, null)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }
}
