package ru.yandex.practicum.accountsservice.dto;

import java.util.UUID;

public record NotificationRequest(
        UUID eventId,
        String login,
        String message
) {
}