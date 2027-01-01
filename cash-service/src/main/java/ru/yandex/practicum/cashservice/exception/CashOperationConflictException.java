package ru.yandex.practicum.cashservice.exception;

import java.util.UUID;

public class CashOperationConflictException extends RuntimeException {

    public CashOperationConflictException(UUID operationId) {
        super("Operation already exists with different parameters: "
                + operationId);
    }
}