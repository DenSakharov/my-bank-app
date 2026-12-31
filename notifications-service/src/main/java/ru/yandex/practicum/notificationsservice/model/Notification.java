package ru.yandex.practicum.notificationsservice.model;

import java.time.Instant;
import java.util.UUID;

public record Notification(
        UUID eventId,
        String login,
        String message,
        Instant createdAt
) {
}