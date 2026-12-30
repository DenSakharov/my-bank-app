package ru.yandex.practicum.accountsservice.client;

import ru.yandex.practicum.accountsservice.model.OutboxEvent;

public interface NotificationClient {

    void send(OutboxEvent event);
}