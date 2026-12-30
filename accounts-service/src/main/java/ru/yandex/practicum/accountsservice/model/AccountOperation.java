package ru.yandex.practicum.accountsservice.model;

import java.time.Instant;
import java.util.UUID;

public record AccountOperation(
        UUID operationId,
        OperationType operationType,
        String sourceLogin,
        String recipientLogin,
        long amount,
        OperationStatus status,
        Long resultBalance,
        String errorCode,
        Instant createdAt
) {}