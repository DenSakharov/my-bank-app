package ru.yandex.practicum.notificationsservice.exception;

import java.util.UUID;

public class NotificationConflictException extends RuntimeException {

    public NotificationConflictException(UUID eventId) {
        super("Notification event already exists with different payload: "
                + eventId);
    }
}