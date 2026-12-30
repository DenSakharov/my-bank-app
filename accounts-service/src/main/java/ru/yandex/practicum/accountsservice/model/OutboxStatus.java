package ru.yandex.practicum.accountsservice.model;

public enum OutboxStatus {
    PENDING,
    PROCESSED,
    FAILED
}