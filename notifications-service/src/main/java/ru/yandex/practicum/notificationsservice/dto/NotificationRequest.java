package ru.yandex.practicum.notificationsservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record NotificationRequest(
        @NotNull
        UUID eventId,

        @NotBlank
        @Size(max = 100)
        String login,

        @NotBlank
        String message
) {
}