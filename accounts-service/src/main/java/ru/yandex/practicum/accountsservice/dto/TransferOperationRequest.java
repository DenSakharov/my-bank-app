package ru.yandex.practicum.accountsservice.dto;

import jakarta.validation.constraints.*;

import java.util.UUID;

public record TransferOperationRequest(
        @NotNull
        UUID operationId,

        @NotBlank
        @Size(max = 100)
        String sourceLogin,

        @NotBlank
        @Size(max = 100)
        String recipientLogin,

        @Positive
        long amount
) {
}