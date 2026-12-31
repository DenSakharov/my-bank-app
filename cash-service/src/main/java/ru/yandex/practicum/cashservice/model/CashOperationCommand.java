package ru.yandex.practicum.cashservice.model;

import java.util.UUID;

public record CashOperationCommand(
        UUID operationId,
        String login,
        CashOperationType operationType,
        long amount
) {
}