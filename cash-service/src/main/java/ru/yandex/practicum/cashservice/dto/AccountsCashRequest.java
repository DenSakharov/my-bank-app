package ru.yandex.practicum.cashservice.dto;

import ru.yandex.practicum.cashservice.model.CashOperationType;

import java.util.UUID;

public record AccountsCashRequest(
        UUID operationId,
        String login,
        CashOperationType operationType,
        long amount
) {
}