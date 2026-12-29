package ru.yandex.practicum.accountsservice.model;

import java.time.LocalDate;
import java.time.Instant;

public record Account(
        String login,
        String name,
        LocalDate birthdate,
        long balance,
        Instant createdAt,
        Instant updatedAt
) {
}