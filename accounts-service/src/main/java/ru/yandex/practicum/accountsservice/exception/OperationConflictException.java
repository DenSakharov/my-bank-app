package ru.yandex.practicum.accountsservice.exception;

public class OperationConflictException
        extends IllegalArgumentException {

    public OperationConflictException(String message) {
        super(message);
    }
}