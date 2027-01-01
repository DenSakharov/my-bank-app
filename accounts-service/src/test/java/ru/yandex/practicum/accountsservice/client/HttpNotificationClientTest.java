package ru.yandex.practicum.accountsservice.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import ru.yandex.practicum.common.outbox.model.OutboxEvent;
import ru.yandex.practicum.common.outbox.model.OutboxStatus;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class HttpNotificationClientTest {

    private static final String URL =
            "http://notifications-service/internal/notifications";

    private static final Instant NOW =
            Instant.parse("2026-12-30T12:00:00Z");

    private static final UUID EVENT_ID = UUID.randomUUID();

    private static final String PAYLOAD = """
            {
                "login": "alice",
                "message": "Account profile updated"
            }
            """;

    private MockRestServiceServer server;
    private HttpNotificationClient client;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();

        server = MockRestServiceServer.bindTo(builder).build();

        client = new HttpNotificationClient(
                builder,
                new ObjectMapper()
        );
    }

    @Test
    void shouldSendNotification() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andExpect(jsonPath("$.eventId").value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.login").value("alice"))
                .andExpect(jsonPath("$.message")
                        .value("Account profile updated"))
                .andRespond(withNoContent());

        client.publish(createEvent(PAYLOAD));

        server.verify();
    }

    @Test
    void shouldPropagateServerError() {
        server.expect(requestTo(URL))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.publish(createEvent(PAYLOAD)))
                .isInstanceOf(RestClientResponseException.class);

        server.verify();
    }

    @Test
    void shouldPropagateUnauthorizedResponse() {
        server.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.publish(createEvent(PAYLOAD)))
                .isInstanceOf(RestClientResponseException.class);

        server.verify();
    }

    @Test
    void shouldPropagateForbiddenResponse() {
        server.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.publish(createEvent(PAYLOAD)))
                .isInstanceOf(RestClientResponseException.class);

        server.verify();
    }

    @Test
    void shouldRejectInvalidPayloadWithoutSendingRequest() {
        assertThatThrownBy(() -> client.publish(createEvent("invalid-json")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to deserialize outbox event");

        server.verify();
    }

    private OutboxEvent createEvent(String payload) {
        return new OutboxEvent(
                EVENT_ID,
                "ACCOUNT_PROFILE_UPDATED",
                "alice",
                payload,
                OutboxStatus.PENDING,
                0,
                NOW,
                NOW,
                null,
                null
        );
    }
}