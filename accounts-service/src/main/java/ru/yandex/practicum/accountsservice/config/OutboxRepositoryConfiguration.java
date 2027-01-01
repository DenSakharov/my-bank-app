package ru.yandex.practicum.accountsservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;

@Configuration(proxyBeanMethods = false)
public class OutboxRepositoryConfiguration {

    @Bean
    public OutboxRepository outboxRepository(JdbcClient jdbcClient) {
        return new OutboxRepository(jdbcClient);
    }
}