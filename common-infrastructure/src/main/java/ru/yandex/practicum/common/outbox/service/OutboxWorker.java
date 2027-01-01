package ru.yandex.practicum.common.outbox.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import ru.yandex.practicum.common.outbox.client.OutboxEventPublisher;
import ru.yandex.practicum.common.outbox.model.OutboxEvent;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;

public class OutboxWorker {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxWorker.class);

    private static final int BATCH_SIZE = 20;
    private static final int MAX_ATTEMPTS = 5;
    private static final long INITIAL_DELAY_SECONDS = 5;

    private final OutboxRepository outboxRepository;
    private final OutboxEventPublisher eventPublisher;

    public OutboxWorker(
            OutboxRepository outboxRepository,
            OutboxEventPublisher eventPublisher
    ) {
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(
            fixedDelayString = "${app.outbox.poll-interval-ms:2000}",
            initialDelayString = "${app.outbox.initial-delay-ms:5000}"
    )
    public void processPendingEvents() {
        var events = outboxRepository.findPending(BATCH_SIZE);

        for (OutboxEvent event : events) {
            processEvent(event);
        }
    }

    private void processEvent(OutboxEvent event) {
        try {
            eventPublisher.publish(event);
        } catch (RuntimeException exception) {
            handleFailure(event, exception);
            return;
        }

        outboxRepository.markProcessed(event.eventId());

        log.debug("Outbox event {} processed", event.eventId());
    }

    private void handleFailure(
            OutboxEvent event,
            RuntimeException exception
    ) {
        int attempt = event.attempts() + 1;
        String error = exception.getClass().getSimpleName();

        if (attempt >= MAX_ATTEMPTS) {
            outboxRepository.markFailed(event.eventId(), error);

            log.error(
                    "Outbox event {} failed after {} attempts",
                    event.eventId(),
                    attempt
            );

            return;
        }

        long delaySeconds =
                INITIAL_DELAY_SECONDS * (1L << (attempt - 1));

        outboxRepository.scheduleRetry(
                event.eventId(),
                delaySeconds,
                error
        );

        log.warn(
                "Outbox event {} delivery failed, retry in {} seconds",
                event.eventId(),
                delaySeconds
        );
    }
}