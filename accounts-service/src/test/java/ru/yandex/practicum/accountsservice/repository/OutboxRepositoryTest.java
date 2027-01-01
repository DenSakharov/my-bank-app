package ru.yandex.practicum.accountsservice.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.common.outbox.model.OutboxEvent;
import ru.yandex.practicum.common.outbox.model.OutboxStatus;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class OutboxRepositoryTest {

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM accounts.outbox_events")
                .update();
    }

    @Test
    void shouldSavePendingEvent() {
        UUID eventId = saveEvent();

        var events = outboxRepository.findPending(20);

        assertThat(events).hasSize(1);

        var event = events.getFirst();

        assertThat(event.eventId()).isEqualTo(eventId);
        assertThat(event.eventType())
                .isEqualTo("ACCOUNT_PROFILE_UPDATED");
        assertThat(event.aggregateId()).isEqualTo("alice");
        assertThat(event.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.attempts()).isZero();
        assertThat(event.createdAt()).isNotNull();
        assertThat(event.nextRetryAt()).isNotNull();
        assertThat(event.processedAt()).isNull();
        assertThat(event.lastError()).isNull();
    }

    @Test
    void shouldLimitBatchSize() {
        saveEvent();
        saveEvent();
        saveEvent();

        assertThat(outboxRepository.findPending(2))
                .hasSize(2);
    }

    @Test
    void shouldReturnOldestReadyEventFirst() {
        UUID first = saveEvent();
        UUID second = saveEvent();

        jdbcClient.sql("""
                UPDATE accounts.outbox_events
                SET next_retry_at = CURRENT_TIMESTAMP
                    - INTERVAL '1 minute'
                WHERE event_id = :eventId
                """)
                .param("eventId", first)
                .update();

        assertThat(outboxRepository.findPending(20))
                .extracting(OutboxEvent::eventId)
                .containsExactly(first, second);
    }

    @Test
    void shouldMarkEventAsProcessed() {
        UUID eventId = saveEvent();

        outboxRepository.markProcessed(eventId);

        assertThat(outboxRepository.findPending(20))
                .isEmpty();

        var state = getState(eventId);

        assertThat(state)
                .containsEntry("status", "PROCESSED")
                .containsEntry("attempts", 1)
                .containsEntry("last_error", null);

        assertThat(state.get("processed_at")).isNotNull();
    }

    @Test
    void shouldScheduleRetry() {
        UUID eventId = saveEvent();

        outboxRepository.scheduleRetry(
                eventId,
                30,
                "Notifications unavailable"
        );

        assertThat(outboxRepository.findPending(20))
                .isEmpty();

        assertThat(getState(eventId))
                .containsEntry("status", "PENDING")
                .containsEntry("attempts", 1)
                .containsEntry(
                        "last_error",
                        "Notifications unavailable"
                )
                .containsEntry("processed_at", null);

        Boolean delayed = jdbcClient.sql("""
                SELECT next_retry_at =
                    CURRENT_TIMESTAMP + INTERVAL '30 seconds'
                FROM accounts.outbox_events
                WHERE event_id = :eventId
                """)
                .param("eventId", eventId)
                .query(Boolean.class)
                .single();

        assertThat(delayed).isTrue();
    }

    @Test
    void shouldReturnEventWhenRetryBecomesDue() {
        UUID eventId = saveEvent();

        outboxRepository.scheduleRetry(
                eventId,
                30,
                "Timeout"
        );

        jdbcClient.sql("""
                UPDATE accounts.outbox_events
                SET next_retry_at = CURRENT_TIMESTAMP
                    - INTERVAL '1 second'
                WHERE event_id = :eventId
                """)
                .param("eventId", eventId)
                .update();

        assertThat(outboxRepository.findPending(20))
                .extracting(OutboxEvent::eventId)
                .containsExactly(eventId);
    }

    @Test
    void shouldMarkEventAsFailed() {
        UUID eventId = saveEvent();

        outboxRepository.markFailed(
                eventId,
                "Retry limit exceeded"
        );

        assertThat(outboxRepository.findPending(20))
                .isEmpty();

        assertThat(getState(eventId))
                .containsEntry("status", "FAILED")
                .containsEntry("attempts", 1)
                .containsEntry(
                        "last_error",
                        "Retry limit exceeded"
                );
    }

    @Test
    void shouldAccumulateDeliveryAttempts() {
        UUID eventId = saveEvent();

        outboxRepository.scheduleRetry(eventId, 5, "Timeout");
        outboxRepository.scheduleRetry(eventId, 10, "Unavailable");
        outboxRepository.markProcessed(eventId);

        assertThat(getState(eventId))
                .containsEntry("status", "PROCESSED")
                .containsEntry("attempts", 3)
                .containsEntry("last_error", null);
    }

    @Test
    void shouldNotModifyProcessedEvent() {
        UUID eventId = saveEvent();

        outboxRepository.markProcessed(eventId);

        outboxRepository.scheduleRetry(eventId, 5, "Timeout");
        outboxRepository.markFailed(eventId, "Failure");
        outboxRepository.markProcessed(eventId);

        assertThat(getState(eventId))
                .containsEntry("status", "PROCESSED")
                .containsEntry("attempts", 1)
                .containsEntry("last_error", null);
    }

    @Test
    void shouldNotModifyFailedEvent() {
        UUID eventId = saveEvent();

        outboxRepository.markFailed(eventId, "Failure");

        outboxRepository.markProcessed(eventId);
        outboxRepository.scheduleRetry(eventId, 5, "Timeout");

        assertThat(getState(eventId))
                .containsEntry("status", "FAILED")
                .containsEntry("attempts", 1)
                .containsEntry("last_error", "Failure");
    }

    private UUID saveEvent() {
        UUID eventId = UUID.randomUUID();

        outboxRepository.save(
                eventId,
                "ACCOUNT_PROFILE_UPDATED",
                "alice",
                """
                {
                    "login": "alice",
                    "message": "Account profile updated"
                }
                """
        );

        return eventId;
    }

    private java.util.Map<String, Object> getState(UUID eventId) {
        return jdbcClient.sql("""
                SELECT status,
                       attempts,
                       processed_at,
                       next_retry_at,
                       last_error
                FROM accounts.outbox_events
                WHERE event_id = :eventId
                """)
                .param("eventId", eventId)
                .query()
                .singleRow();
    }
}