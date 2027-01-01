package ru.yandex.practicum.cashservice.model;

import java.util.UUID;

public record CashOperationCompletedEvent(
        UUID operationId,
        String login,
        String message
) {
}