package ru.yandex.practicum.accountsservice.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import ru.yandex.practicum.common.outbox.client.OutboxEventPublisher;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;
import ru.yandex.practicum.common.outbox.service.OutboxWorker;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "app.outbox",
        name = "enabled",
        havingValue = "true"
)
public class OutboxConfiguration {

    @Bean
    public OutboxWorker outboxWorker(
            OutboxRepository outboxRepository,
            OutboxEventPublisher eventPublisher
    ) {
        return new OutboxWorker(
                outboxRepository,
                eventPublisher
        );
    }
}