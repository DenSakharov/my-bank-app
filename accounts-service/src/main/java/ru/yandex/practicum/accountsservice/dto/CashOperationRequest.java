package ru.yandex.practicum.accountsservice.dto;

import jakarta.validation.constraints.*;
import ru.yandex.practicum.accountsservice.model.OperationType;

import java.util.UUID;

public record CashOperationRequest(
        @NotNull
        UUID operationId,

        @NotBlank
        @Size(max = 100)
        String login,

        @NotNull
        OperationType operationType,

        @Positive
        long amount
) {
}