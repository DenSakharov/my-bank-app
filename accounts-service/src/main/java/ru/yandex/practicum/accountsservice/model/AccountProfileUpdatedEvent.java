package ru.yandex.practicum.accountsservice.model;

public record AccountProfileUpdatedEvent(
        String login,
        String message
) {
}