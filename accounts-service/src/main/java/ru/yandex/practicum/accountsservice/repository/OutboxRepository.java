package ru.yandex.practicum.accountsservice.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class OutboxRepository {

    private final JdbcClient jdbcClient;

    public OutboxRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void save(
            UUID eventId,
            String eventType,
            String aggregateId,
            String payload
    ) {
        jdbcClient.sql("""
                INSERT INTO accounts.outbox_events (
                    event_id,
                    event_type,
                    aggregate_id,
                    payload
                )
                VALUES (
                    :eventId,
                    :eventType,
                    :aggregateId,
                    CAST(:payload AS JSONB)
                )
                """)
                .param("eventId", eventId)
                .param("eventType", eventType)
                .param("aggregateId", aggregateId)
                .param("payload", payload)
                .update();
    }
}