package ru.yandex.practicum.accountsservice.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ru.yandex.practicum.accountsservice.dto.NotificationRequest;
import ru.yandex.practicum.accountsservice.model.AccountProfileUpdatedEvent;
import ru.yandex.practicum.common.outbox.client.OutboxEventPublisher;
import ru.yandex.practicum.common.outbox.model.OutboxEvent;

import static org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver.clientRegistrationId;
import static org.springframework.security.oauth2.client.web.client.RequestAttributePrincipalResolver.principal;

@Component
public class HttpNotificationClient implements OutboxEventPublisher {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public HttpNotificationClient(
            @LoadBalanced RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClientBuilder.clone()
                .baseUrl("http://notifications-service")
                .build();

        this.objectMapper = objectMapper;
    }

    @Override
    public void publish(OutboxEvent event) {
        var payload = deserialize(event.payload());

        var request = new NotificationRequest(
                event.eventId(),
                payload.login(),
                payload.message()
        );

        restClient.post()
                .uri("/internal/notifications")
                .attributes(clientRegistrationId("accounts-service"))
                .attributes(principal("accounts-service"))
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

    private AccountProfileUpdatedEvent deserialize(String payload) {
        try {
            return objectMapper.readValue(
                    payload,
                    AccountProfileUpdatedEvent.class
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Failed to deserialize outbox event",
                    exception
            );
        }
    }
}