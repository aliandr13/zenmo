package com.github.aliandr13.zenmo.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.github.aliandr13.zenmo.account.AccountType;
import com.github.aliandr13.zenmo.account.dto.AccountRequest;
import com.github.aliandr13.zenmo.account.dto.AccountResponse;
import com.github.aliandr13.zenmo.auth.dto.LoginRequest;
import com.github.aliandr13.zenmo.auth.dto.RegisterRequest;
import com.github.aliandr13.zenmo.auth.dto.TokensResponse;
import com.github.aliandr13.zenmo.transaction.TransactionStatus;
import com.github.aliandr13.zenmo.transaction.dto.TransactionRequest;
import com.github.aliandr13.zenmo.transaction.dto.TransactionResponse;
import com.github.aliandr13.zenmo.transfer.dto.TransferRequest;
import com.github.aliandr13.zenmo.transfer.dto.TransferResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import static com.github.aliandr13.zenmo.account.AccountType.CHECKING;
import static com.github.aliandr13.zenmo.account.AccountType.CREDIT;
import static com.github.aliandr13.zenmo.account.AccountType.SAVINGS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TransferControllerIT {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @LocalServerPort
    private int port;

    private final RestClient client = IntegrationTestRestClient.create();
    private String token;

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PageResponse(List<TransactionResponse> content, long totalElements) {
    }

    @BeforeEach
    void setUp() {
        token = loginAndGetToken();
    }

    @Test
    void postedTransferMovesBothBalancesAndShowsLegsInList() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse card = createCard("Visa", "-300.00");

        TransferResponse created = createTransfer(
                new TransferRequest(checking.id(), card.id(), new BigDecimal("200.00"), DAY, DAY, "Card payment",
                        TransactionStatus.POSTED));

        assertThat(created.fromAccountId()).isEqualTo(checking.id());
        assertThat(created.toAccountId()).isEqualTo(card.id());
        assertThat(created.amount()).isEqualByComparingTo("200.00");
        assertThat(created.currency()).isEqualTo("USD");
        assertThat(balance(checking.id())).isEqualByComparingTo("800.00");
        assertThat(balance(card.id())).isEqualByComparingTo("-100.00");

        PageResponse page = client.get()
                .uri(base() + "/api/transactions?size=10")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(new ParameterizedTypeReference<PageResponse>() {
                });
        assertThat(page.totalElements()).isEqualTo(2);
        TransactionResponse out = page.content().stream()
                .filter(t -> t.id().equals(created.outTransactionId())).findFirst().orElseThrow();
        TransactionResponse in = page.content().stream()
                .filter(t -> t.id().equals(created.inTransactionId())).findFirst().orElseThrow();
        assertThat(out.transferId()).isEqualTo(created.id());
        assertThat(out.accountId()).isEqualTo(checking.id());
        assertThat(out.counterpartAccountId()).isEqualTo(card.id());
        assertThat(out.amount()).isEqualByComparingTo("-200.00");
        assertThat(in.counterpartAccountId()).isEqualTo(checking.id());
        assertThat(in.amount()).isEqualByComparingTo("200.00");

        PageResponse cardPage = client.get()
                .uri(base() + "/api/transactions?accountId=" + card.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(new ParameterizedTypeReference<PageResponse>() {
                });
        assertThat(cardPage.content()).extracting(TransactionResponse::id).containsExactly(in.id());

        PageResponse datePage = client.get()
                .uri(base() + "/api/transactions?fromDate=" + DAY + "&toDate=" + DAY + "&size=1")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(new ParameterizedTypeReference<PageResponse>() {
                });
        assertThat(datePage.totalElements()).isEqualTo(2);
        assertThat(datePage.content()).hasSize(1);
        assertThat(datePage.content().getFirst().counterpartAccountId()).isNotNull();

        TransferResponse gotten = client.get()
                .uri(base() + "/api/transfers/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(TransferResponse.class);
        assertThat(gotten).isEqualTo(created);
    }

    @Test
    void pagingReturnsEveryRowOnceAndKeepsTransferLegsTogether() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse savings = createAccount("Savings", SAVINGS, "USD", "0.00");
        List<TransferResponse> transfers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            transfers.add(createTransfer(new TransferRequest(checking.id(), savings.id(),
                    new BigDecimal("1.00"), DAY, DAY, null, TransactionStatus.POSTED)));
        }

        List<TransactionResponse> rows = new ArrayList<>();
        for (int p = 0; p < 6; p++) {
            rows.addAll(client.get()
                    .uri(base() + "/api/transactions?size=1&page=" + p)
                    .header(HttpHeaders.AUTHORIZATION, bearer())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse>() {
                    })
                    .content());
        }

        assertThat(rows).extracting(TransactionResponse::id).doesNotHaveDuplicates().hasSize(6);
        for (int i = 0; i < rows.size(); i += 2) {
            assertThat(rows.get(i).transferId()).isEqualTo(rows.get(i + 1).transferId());
        }
        assertThat(rows).extracting(TransactionResponse::transferId)
                .containsAll(transfers.stream().map(TransferResponse::id).toList());
    }

    @Test
    void updateAndDeleteReconcileBalances() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse savings = createAccount("Savings", SAVINGS, "USD", "0.00");
        TransferResponse created = createTransfer(new TransferRequest(checking.id(), savings.id(),
                new BigDecimal("100.00"), DAY, null, null, TransactionStatus.PENDING));
        assertThat(balance(checking.id())).isEqualByComparingTo("1000.00");

        TransferResponse updated = client.put()
                .uri(base() + "/api/transfers/" + created.id())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(new TransferRequest(checking.id(), savings.id(), new BigDecimal("150.00"), DAY, DAY, null,
                        TransactionStatus.POSTED))
                .retrieve()
                .body(TransferResponse.class);
        assertThat(updated.status()).isEqualTo(TransactionStatus.POSTED);
        assertThat(balance(checking.id())).isEqualByComparingTo("850.00");
        assertThat(balance(savings.id())).isEqualByComparingTo("150.00");

        // Reverse the direction: savings -> checking.
        client.put()
                .uri(base() + "/api/transfers/" + created.id())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(new TransferRequest(savings.id(), checking.id(), new BigDecimal("50.00"), DAY, DAY, null,
                        TransactionStatus.POSTED))
                .retrieve()
                .toBodilessEntity();
        assertThat(balance(checking.id())).isEqualByComparingTo("1050.00");
        assertThat(balance(savings.id())).isEqualByComparingTo("-50.00");

        deleteTransfer(created.id());
        assertThat(balance(checking.id())).isEqualByComparingTo("1000.00");
        assertThat(balance(savings.id())).isEqualByComparingTo("0.00");

        deleteTransfer(created.id()); // idempotent
        assertThatThrownBy(() -> client.get()
                .uri(base() + "/api/transfers/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void transferLegCannotBeEditedOrDeletedAsTransaction() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse card = createCard("Visa", "0.00");
        TransferResponse created = createTransfer(new TransferRequest(checking.id(), card.id(),
                new BigDecimal("10.00"), DAY, DAY, null, TransactionStatus.POSTED));

        assertThatThrownBy(() -> client.put()
                .uri(base() + "/api/transactions/" + created.outTransactionId())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(new TransactionRequest(checking.id(), null, DAY, DAY, new BigDecimal("-99.00"), "USD", null,
                        null, TransactionStatus.POSTED))
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.Conflict.class);
        assertThatThrownBy(() -> client.delete()
                .uri(base() + "/api/transactions/" + created.inTransactionId())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.Conflict.class);

        assertThat(balance(checking.id())).isEqualByComparingTo("990.00");
        assertThat(balance(card.id())).isEqualByComparingTo("10.00");
    }

    @Test
    void rejectsInvalidTransfers() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse euro = createAccount("Euro", CHECKING, "EUR", "0.00");

        assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), checking.id(),
                BigDecimal.ONE, DAY, DAY, null, TransactionStatus.POSTED)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), euro.id(),
                BigDecimal.ONE, DAY, DAY, null, TransactionStatus.POSTED)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), euro.id(),
                new BigDecimal("-5.00"), DAY, DAY, null, TransactionStatus.POSTED)))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), UUID.randomUUID(),
                BigDecimal.ONE, DAY, DAY, null, TransactionStatus.POSTED)))
                .isInstanceOf(HttpClientErrorException.NotFound.class);

        // More than 2 decimals would be rounded in the legs but not in the balance update.
        AccountResponse savings = createAccount("Savings", SAVINGS, "USD", "0.00");
        for (String amount : List.of("0.005", "0.001", "1.999")) {
            assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), savings.id(),
                    new BigDecimal(amount), DAY, DAY, null, TransactionStatus.POSTED)))
                    .isInstanceOf(HttpClientErrorException.BadRequest.class);
        }
        assertThatThrownBy(() -> client.post()
                .uri(base() + "/api/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(new TransactionRequest(checking.id(), null, DAY, DAY, new BigDecimal("-0.005"), "USD", null,
                        null, TransactionStatus.POSTED))
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.BadRequest.class);

        assertThat(balance(checking.id())).isEqualByComparingTo("1000.00");
        assertThat(balance(savings.id())).isEqualByComparingTo("0.00");
    }

    @Test
    void otherUserCannotSeeOrUseTransfer() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse card = createCard("Visa", "0.00");
        TransferResponse created = createTransfer(new TransferRequest(checking.id(), card.id(),
                new BigDecimal("10.00"), DAY, DAY, null, TransactionStatus.POSTED));

        token = loginAndGetToken();
        assertThatThrownBy(() -> client.get()
                .uri(base() + "/api/transfers/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.NotFound.class);
        assertThatThrownBy(() -> createTransfer(new TransferRequest(checking.id(), card.id(),
                BigDecimal.ONE, DAY, DAY, null, TransactionStatus.POSTED)))
                .isInstanceOf(HttpClientErrorException.NotFound.class);
        deleteTransfer(created.id()); // no-op for another user
    }

    @Test
    void deletingAnAccountLeavesAnIncompleteTransferThatCanBeDeleted() {
        AccountResponse checking = createAccount("Checking", CHECKING, "USD", "1000.00");
        AccountResponse card = createCard("Visa", "0.00");
        TransferResponse created = createTransfer(new TransferRequest(checking.id(), card.id(),
                new BigDecimal("10.00"), DAY, DAY, null, TransactionStatus.POSTED));

        client.delete()
                .uri(base() + "/api/accounts/" + card.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .toBodilessEntity();

        TransferResponse orphan = client.get()
                .uri(base() + "/api/transfers/" + created.id())
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(TransferResponse.class);
        assertThat(orphan.toAccountId()).isNull();
        assertThat(orphan.fromAccountId()).isEqualTo(checking.id());

        assertThatThrownBy(() -> client.put()
                .uri(base() + "/api/transfers/" + created.id())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(new TransferRequest(checking.id(), card.id(), BigDecimal.ONE, DAY, DAY, null,
                        TransactionStatus.POSTED))
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.Conflict.class);

        deleteTransfer(created.id());
        assertThat(balance(checking.id())).isEqualByComparingTo("1000.00");
    }

    private String base() {
        return "http://localhost:" + port;
    }

    private String bearer() {
        return "Bearer " + token;
    }

    private String loginAndGetToken() {
        String email = "transfer-" + UUID.randomUUID() + "@example.com";
        client.post()
                .uri(base() + "/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new RegisterRequest(email, "password123"))
                .retrieve()
                .toBodilessEntity();
        return client.post()
                .uri(base() + "/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginRequest(email, "password123"))
                .retrieve()
                .body(TokensResponse.class)
                .accessToken();
    }

    private AccountResponse createAccount(String name, AccountType type, String currency, String balance) {
        return postAccount(new AccountRequest(name, type, currency, null, new BigDecimal(balance), null, null, null));
    }

    private AccountResponse createCard(String name, String balance) {
        return postAccount(new AccountRequest(name, CREDIT, "USD", new BigDecimal("5000.00"),
                new BigDecimal(balance), null, 10, 5));
    }

    private AccountResponse postAccount(AccountRequest request) {
        return client.post()
                .uri(base() + "/api/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(request)
                .retrieve()
                .body(AccountResponse.class);
    }

    private BigDecimal balance(UUID accountId) {
        return client.get()
                .uri(base() + "/api/accounts/" + accountId)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .body(AccountResponse.class)
                .currentBalance();
    }

    private TransferResponse createTransfer(TransferRequest request) {
        return client.post()
                .uri(base() + "/api/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .body(request)
                .retrieve()
                .body(TransferResponse.class);
    }

    private void deleteTransfer(UUID id) {
        client.delete()
                .uri(base() + "/api/transfers/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve()
                .toBodilessEntity();
    }
}
