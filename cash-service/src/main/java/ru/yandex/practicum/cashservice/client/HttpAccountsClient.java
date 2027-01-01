package ru.yandex.practicum.cashservice.client;

import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ru.yandex.practicum.cashservice.dto.AccountsCashRequest;
import ru.yandex.practicum.cashservice.dto.AccountsOperationResponse;

import static org.springframework.security.oauth2.client.web.client
        .RequestAttributeClientRegistrationIdResolver.clientRegistrationId;
import static org.springframework.security.oauth2.client.web.client
        .RequestAttributePrincipalResolver.principal;

@Component
public class HttpAccountsClient implements AccountsClient {

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;

    public HttpAccountsClient(
            @LoadBalanced RestClient.Builder builder,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory
    ) {
        this.restClient = builder.clone()
                .baseUrl("http://accounts-service")
                .build();

        this.circuitBreaker =
                circuitBreakerFactory.create("accounts-service");
    }

    @Override
    public AccountsOperationResponse execute(
            AccountsCashRequest request
    ) {
        return circuitBreaker.run(() -> sendRequest(request));
    }

    private AccountsOperationResponse sendRequest(
            AccountsCashRequest request
    ) {
        var response = restClient.post()
                .uri("/internal/accounts/cash")
                .attributes(clientRegistrationId("cash-service"))
                .attributes(principal("cash-service"))
                .body(request)
                .retrieve()
                .body(AccountsOperationResponse.class);

        if (response == null) {
            throw new IllegalStateException(
                    "Accounts service returned an empty response"
            );
        }

        return response;
    }
}