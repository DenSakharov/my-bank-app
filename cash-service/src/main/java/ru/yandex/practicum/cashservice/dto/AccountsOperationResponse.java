package ru.yandex.practicum.cashservice.dto;

import ru.yandex.practicum.cashservice.model.CashOperationStatus;

import java.util.UUID;

public record AccountsOperationResponse(
        UUID operationId,
        CashOperationStatus status,
        Long resultBalance,
        String errorCode
) {
}