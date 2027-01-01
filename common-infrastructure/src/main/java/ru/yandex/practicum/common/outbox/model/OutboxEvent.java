package ru.yandex.practicum.common.outbox.model;

import java.time.Instant;
import java.util.UUID;

public record OutboxEvent(
        UUID eventId,
        String eventType,
        String aggregateId,
        String payload,
        OutboxStatus status,
        int attempts,
        Instant createdAt,
        Instant nextRetryAt,
        Instant processedAt,
        String lastError
) {
}