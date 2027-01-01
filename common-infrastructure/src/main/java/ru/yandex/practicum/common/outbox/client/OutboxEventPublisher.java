package ru.yandex.practicum.common.outbox.client;

import ru.yandex.practicum.common.outbox.model.OutboxEvent;

@FunctionalInterface
public interface OutboxEventPublisher {

    void publish(OutboxEvent event);
}