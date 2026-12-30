package ru.yandex.practicum.accountsservice.model;

import java.util.UUID;

public record OperationCommand(
        UUID operationId,
        OperationType operationType,
        String sourceLogin,
        String recipientLogin,
        long amount
) {}