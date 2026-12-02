package com.github.aliandr13.zenmo.integration;

import com.github.aliandr13.zenmo.account.AccountType;
import com.github.aliandr13.zenmo.account.dto.AccountRequest;
import com.github.aliandr13.zenmo.account.dto.AccountResponse;
import com.github.aliandr13.zenmo.auth.dto.LoginRequest;
import com.github.aliandr13.zenmo.auth.dto.RegisterRequest;
import com.github.aliandr13.zenmo.auth.dto.TokensResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import static com.github.aliandr13.zenmo.account.AccountType.CASH;
import static com.github.aliandr13.zenmo.account.AccountType.CHECKING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountControllerIT {

    @LocalServerPort
    private int port;

    private String base() {
        return "http://localhost:" + port;
    }

    private String loginAndGetToken() {
        String email = "acc-" + UUID.randomUUID() + "@example.com";
        RestClient client = IntegrationTestRestClient.create();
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

    @Test
    void createAndListAccounts() {
        String token = loginAndGetToken();
        RestClient client = IntegrationTestRestClient.create();

        // CREATE account
        AccountRequest create =
                new AccountRequest("Main Checking", CHECKING, "USD", null, null, null, null, null);
        AccountResponse created = client.post()
                .uri(base() + "/api/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(create)
                .retrieve()
                .body(AccountResponse.class);

        assertThat(created).isNotNull();
        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("Main Checking");
        assertThat(created.type()).isEqualTo(CHECKING);
        assertThat(created.currency()).isEqualTo("USD");
        assertThat(created.archived()).isFalse();

        // GET all accounts
        List<AccountResponse> list = client.get()
                .uri(base() + "/api/accounts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<List<AccountResponse>>() {
                });

        assertThat(list).hasSize(1);
        assertThat(list.getFirst().id()).isEqualTo(created.id());

        // UPDATE account (balances omitted in body — should stay as create defaults)
        AccountRequest update =
                new AccountRequest("Renamed Checking", CHECKING, "USD", null, null, null, null, null);
        AccountResponse updated = client.put()
                .uri(base() + "/api/accounts/" + created.id())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(update)
                .retrieve()
                .body(AccountResponse.class);

        assertThat(updated.name()).isEqualTo("Renamed Checking");
        assertThat(updated.currentBalance()).isEqualByComparingTo(created.currentBalance());
        assertThat(updated.statementBalance()).isEqualByComparingTo(created.statementBalance());

        AccountResponse fetched = client.get()
                .uri(base() + "/api/accounts/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(AccountResponse.class);
        assertThat(fetched.name()).isEqualTo("Renamed Checking");

        // DELETE ACCOUNT
        client.delete()
                .uri(base() + "/api/accounts/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity();

        // GET all accounts
        list = client.get()
                .uri(base() + "/api/accounts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        assertThat(list).isEmpty();
    }

    private AccountResponse create(String token, AccountRequest request) {
        return IntegrationTestRestClient.create().post()
                .uri(base() + "/api/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(request)
                .retrieve()
                .body(AccountResponse.class);
    }

    private int delete(String token, UUID id) {
        return IntegrationTestRestClient.create().delete()
                .uri(base() + "/api/accounts/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity()
                .getStatusCode()
                .value();
    }

    private AccountResponse get(String token, UUID id) {
        return IntegrationTestRestClient.create().get()
                .uri(base() + "/api/accounts/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(AccountResponse.class);
    }

    private static AccountRequest request(String name, AccountType type) {
        return new AccountRequest(name, type, "USD", null, null, null, null, null);
    }

    private static void assertConflict(Throwable e) {
        assertThat(e).isInstanceOf(HttpClientErrorException.Conflict.class);
        assertThat(((HttpClientErrorException) e).getResponseBodyAsString())
                .contains("Account with this name and type already exists");
    }

    @Test
    void duplicateNameAndTypeIsRejectedWith409OnCreateAndUpdate() {
        String token = loginAndGetToken();
        create(token, request("Wallet", CHECKING));
        AccountResponse cash = create(token, request("Wallet", CASH));

        assertThatThrownBy(() -> create(token, request("Wallet", CHECKING)))
                .satisfies(AccountControllerIT::assertConflict);
        assertThatThrownBy(() -> IntegrationTestRestClient.create().put()
                .uri(base() + "/api/accounts/" + cash.id())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(request("Wallet", CHECKING))
                .retrieve()
                .toBodilessEntity())
                .satisfies(AccountControllerIT::assertConflict);
        assertThat(get(token, cash.id()).type()).isEqualTo(CASH);
    }

    @Test
    void nameDifferingOnlyInCaseOrSpacesIsADuplicate() {
        String token = loginAndGetToken();
        create(token, request("Visa", CHECKING));

        assertThatThrownBy(() -> create(token, request("Visa ", CHECKING)))
                .satisfies(AccountControllerIT::assertConflict);
        assertThatThrownBy(() -> create(token, request("  vISA", CHECKING)))
                .satisfies(AccountControllerIT::assertConflict);
        assertThat(create(token, request(" Visa ", CASH)).name()).isEqualTo("Visa");
    }

    @Test
    void deleteIsIdempotent() {
        String token = loginAndGetToken();
        AccountResponse own = create(token, request("Main", CHECKING));

        assertThat(delete(token, own.id())).isEqualTo(204);
        assertThat(delete(token, own.id())).isEqualTo(204);
        assertThat(delete(token, UUID.randomUUID())).isEqualTo(204);
        assertThatThrownBy(() -> get(token, own.id())).isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void deleteOfAnotherUsersAccountReturns204AndKeepsIt() {
        String ownerToken = loginAndGetToken();
        AccountResponse foreign = create(ownerToken, request("Main", CHECKING));
        String otherToken = loginAndGetToken();

        assertThat(delete(otherToken, foreign.id())).isEqualTo(204);

        assertThat(get(ownerToken, foreign.id()).name()).isEqualTo("Main");
    }
}
