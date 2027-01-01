package ru.yandex.practicum.cashservice.client;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import ru.yandex.practicum.cashservice.dto.AccountsCashRequest;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class HttpAccountsClientTest {

    private MockRestServiceServer server;
    private HttpAccountsClient client;
    private AccountsCashRequest request;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();

        server = MockRestServiceServer.bindTo(builder).build();

        var factory = new Resilience4JCircuitBreakerFactory(
                CircuitBreakerRegistry.ofDefaults(),
                TimeLimiterRegistry.ofDefaults(),
                null
        );

        factory.configureDefault(id ->
                new Resilience4JConfigBuilder(id)
                        .circuitBreakerConfig(
                                CircuitBreakerConfig.custom()
                                        .slidingWindowSize(5)
                                        .minimumNumberOfCalls(5)
                                        .failureRateThreshold(50)
                                        .build()
                        )
                        .build()
        );

        client = new HttpAccountsClient(builder, factory);

        request = new AccountsCashRequest(
                UUID.randomUUID(),
                "alice",
                CashOperationType.DEPOSIT,
                500
        );
    }

    @Test
    void shouldReturnCompletedOperation() {
        server.expect(requestTo(
                        "http://accounts-service/internal/accounts/cash"
                ))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.operationId")
                        .value(request.operationId().toString()))
                .andExpect(jsonPath("$.login").value("alice"))
                .andExpect(jsonPath("$.operationType").value("DEPOSIT"))
                .andExpect(jsonPath("$.amount").value(500))
                .andRespond(withSuccess("""
                        {
                            "operationId": "%s",
                            "status": "COMPLETED",
                            "resultBalance": 1500,
                            "errorCode": null
                        }
                        """.formatted(request.operationId()),
                        MediaType.APPLICATION_JSON));

        var response = client.execute(request);

        assertThat(response.operationId())
                .isEqualTo(request.operationId());
        assertThat(response.status())
                .isEqualTo(CashOperationStatus.COMPLETED);
        assertThat(response.resultBalance()).isEqualTo(1500L);
        assertThat(response.errorCode()).isNull();

        server.verify();
    }

    @Test
    void shouldReturnRejectedOperation() {
        server.expect(requestTo(
                        "http://accounts-service/internal/accounts/cash"
                ))
                .andRespond(withSuccess("""
                        {
                            "operationId": "%s",
                            "status": "REJECTED",
                            "resultBalance": null,
                            "errorCode": "INSUFFICIENT_FUNDS"
                        }
                        """.formatted(request.operationId()),
                        MediaType.APPLICATION_JSON));

        var response = client.execute(request);

        assertThat(response.status())
                .isEqualTo(CashOperationStatus.REJECTED);
        assertThat(response.resultBalance()).isNull();
        assertThat(response.errorCode())
                .isEqualTo("INSUFFICIENT_FUNDS");

        server.verify();
    }

    @Test
    void shouldPropagateServerFailure() {
        server.expect(requestTo(
                        "http://accounts-service/internal/accounts/cash"
                ))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.execute(request))
                .isInstanceOf(RuntimeException.class);

        server.verify();
    }

    @Test
    void shouldRejectEmptyResponse() {
        server.expect(requestTo(
                        "http://accounts-service/internal/accounts/cash"
                ))
                .andRespond(withSuccess());

        assertThatThrownBy(() -> client.execute(request))
                .isInstanceOf(RuntimeException.class);

        server.verify();
    }

    @Test
    void shouldOpenCircuitAfterRepeatedFailures() {
        server.expect(
                        times(5),
                        requestTo(
                                "http://accounts-service/internal/accounts/cash"
                        )
                )
                .andRespond(withServerError());

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> client.execute(request))
                    .isInstanceOf(RuntimeException.class);
        }

        assertThatThrownBy(() -> client.execute(request))
                .isInstanceOf(RuntimeException.class)
                .hasStackTraceContaining("CallNotPermittedException");

        server.verify();
    }

    @Test
    void shouldNotOpenCircuitForBusinessRejections() {
        server.expect(
                        times(6),
                        requestTo(
                                "http://accounts-service/internal/accounts/cash"
                        )
                )
                .andRespond(withSuccess("""
                        {
                            "operationId": "%s",
                            "status": "REJECTED",
                            "resultBalance": null,
                            "errorCode": "INSUFFICIENT_FUNDS"
                        }
                        """.formatted(request.operationId()),
                        MediaType.APPLICATION_JSON));

        for (int i = 0; i < 6; i++) {
            assertThat(client.execute(request).status())
                    .isEqualTo(CashOperationStatus.REJECTED);
        }

        server.verify();
    }
}