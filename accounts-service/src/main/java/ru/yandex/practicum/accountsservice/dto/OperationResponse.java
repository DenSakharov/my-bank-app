package ru.yandex.practicum.accountsservice.dto;

import ru.yandex.practicum.accountsservice.model.AccountOperation;
import ru.yandex.practicum.accountsservice.model.OperationStatus;

import java.util.UUID;

public record OperationResponse(
        UUID operationId,
        OperationStatus status,
        Long resultBalance,
        String errorCode
) {
    public static OperationResponse from(
            AccountOperation operation
    ) {
        return new OperationResponse(
                operation.operationId(),
                operation.status(),
                operation.resultBalance(),
                operation.errorCode()
        );
    }
}