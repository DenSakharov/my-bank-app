package ru.yandex.practicum.cashservice.model;

import java.time.Instant;
import java.util.UUID;

public record CashOperation(
        UUID operationId,
        String login,
        CashOperationType operationType,
        long amount,
        CashOperationStatus status,
        Long resultBalance,
        String errorCode,
        Instant createdAt,
        Instant updatedAt
) {
}