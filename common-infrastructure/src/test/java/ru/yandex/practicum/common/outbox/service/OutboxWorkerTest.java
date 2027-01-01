package ru.yandex.practicum.common.outbox.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.yandex.practicum.common.outbox.client.OutboxEventPublisher;
import ru.yandex.practicum.common.outbox.model.OutboxEvent;
import ru.yandex.practicum.common.outbox.model.OutboxStatus;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;
import ru.yandex.practicum.common.outbox.service.OutboxWorker;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxWorkerTest {

    private static final Instant NOW =
            Instant.parse("2026-12-30T12:00:00Z");

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private OutboxEventPublisher eventPublisher;

    private OutboxWorker worker;

    @BeforeEach
    void setUp() {
        worker = new OutboxWorker(
                outboxRepository,
                eventPublisher
        );
    }

    @Test
    void shouldDoNothingWhenQueueIsEmpty() {
        when(outboxRepository.findPending(20))
                .thenReturn(List.of());

        worker.processPendingEvents();

        verify(outboxRepository).findPending(20);
        verifyNoInteractions(eventPublisher);
        verifyNoMoreInteractions(outboxRepository);
    }

    @Test
    void shouldMarkSuccessfullyDeliveredEventAsProcessed() {
        var event = event(0);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(event));

        worker.processPendingEvents();

        var order = inOrder(
                eventPublisher,
                outboxRepository
        );

        order.verify(eventPublisher).publish(event);
        order.verify(outboxRepository)
                .markProcessed(event.eventId());

        verify(outboxRepository, never())
                .scheduleRetry(any(), anyLong(), anyString());

        verify(outboxRepository, never())
                .markFailed(any(), anyString());
    }

    @ParameterizedTest
    @CsvSource({
            "0, 5",
            "1, 10",
            "2, 20",
            "3, 40"
    })
    void shouldScheduleRetryWithExponentialBackoff(
            int previousAttempts,
            long expectedDelay
    ) {
        var event = event(previousAttempts);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(event));

        doThrow(new IllegalStateException("Unavailable"))
                .when(eventPublisher)
                .publish(event);

        worker.processPendingEvents();

        verify(outboxRepository).scheduleRetry(
                event.eventId(),
                expectedDelay,
                "IllegalStateException"
        );

        verify(outboxRepository, never())
                .markProcessed(any());

        verify(outboxRepository, never())
                .markFailed(any(), anyString());
    }

    @Test
    void shouldMarkEventAsFailedAfterFifthAttempt() {
        var event = event(4);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(event));

        doThrow(new IllegalStateException("Unavailable"))
                .when(eventPublisher)
                .publish(event);

        worker.processPendingEvents();

        verify(outboxRepository).markFailed(
                event.eventId(),
                "IllegalStateException"
        );

        verify(outboxRepository, never())
                .scheduleRetry(any(), anyLong(), anyString());

        verify(outboxRepository, never())
                .markProcessed(any());
    }

    @Test
    void shouldAllowSuccessfulDeliveryOnFifthAttempt() {
        var event = event(4);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(event));

        worker.processPendingEvents();

        verify(eventPublisher).publish(event);
        verify(outboxRepository)
                .markProcessed(event.eventId());

        verify(outboxRepository, never())
                .markFailed(any(), anyString());
    }

    @Test
    void shouldContinueProcessingAfterDeliveryFailure() {
        var first = event(0);
        var second = event(0);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(first, second));

        doThrow(new IllegalStateException("Unavailable"))
                .when(eventPublisher)
                .publish(first);

        worker.processPendingEvents();

        verify(outboxRepository).scheduleRetry(
                first.eventId(),
                5,
                "IllegalStateException"
        );

        verify(eventPublisher).publish(second);

        verify(outboxRepository)
                .markProcessed(second.eventId());
    }

    @Test
    void shouldNotTreatDatabaseFailureAsDeliveryFailure() {
        var event = event(0);

        when(outboxRepository.findPending(20))
                .thenReturn(List.of(event));

        doThrow(new IllegalStateException("Database unavailable"))
                .when(outboxRepository)
                .markProcessed(event.eventId());

        assertThatThrownBy(worker::processPendingEvents)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Database unavailable");

        verify(eventPublisher).publish(event);

        verify(outboxRepository, never())
                .scheduleRetry(any(), anyLong(), anyString());

        verify(outboxRepository, never())
                .markFailed(any(), anyString());
    }

    private OutboxEvent event(int attempts) {
        return new OutboxEvent(
                UUID.randomUUID(),
                "ACCOUNT_PROFILE_UPDATED",
                "alice",
                """
                {
                    "login": "alice",
                    "message": "Account profile updated"
                }
                """,
                OutboxStatus.PENDING,
                attempts,
                NOW,
                NOW,
                null,
                null
        );
    }
}