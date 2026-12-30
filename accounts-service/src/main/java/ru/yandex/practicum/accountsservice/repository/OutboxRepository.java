package ru.yandex.practicum.accountsservice.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.accountsservice.model.OutboxEvent;
import ru.yandex.practicum.accountsservice.model.OutboxStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class OutboxRepository {

    private static final RowMapper<OutboxEvent> OUTBOX_ROW_MAPPER =
            (rs, rowNum) -> {
                var processedAt = rs.getObject(
                        "processed_at",
                        OffsetDateTime.class
                );

                return new OutboxEvent(
                        rs.getObject("event_id", UUID.class),
                        rs.getString("event_type"),
                        rs.getString("aggregate_id"),
                        rs.getString("payload"),
                        OutboxStatus.valueOf(rs.getString("status")),
                        rs.getInt("attempts"),
                        rs.getObject("created_at", OffsetDateTime.class)
                                .toInstant(),
                        rs.getObject("next_retry_at", OffsetDateTime.class)
                                .toInstant(),
                        processedAt == null ? null : processedAt.toInstant(),
                        rs.getString("last_error")
                );
            };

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

    public List<OutboxEvent> findPending(int limit) {
        return jdbcClient.sql("""
                SELECT event_id,
                       event_type,
                       aggregate_id,
                       payload,
                       status,
                       attempts,
                       created_at,
                       next_retry_at,
                       processed_at,
                       last_error
                FROM accounts.outbox_events
                WHERE status = 'PENDING'
                  AND next_retry_at <= CURRENT_TIMESTAMP
                ORDER BY next_retry_at, created_at, event_id
                LIMIT :limit
                """)
                .param("limit", limit)
                .query(OUTBOX_ROW_MAPPER)
                .list();
    }

    public void markProcessed(UUID eventId) {
        jdbcClient.sql("""
            UPDATE accounts.outbox_events
            SET status = 'PROCESSED',
                attempts = attempts + 1,
                processed_at = CURRENT_TIMESTAMP,
                last_error = NULL
            WHERE event_id = :eventId
              AND status = 'PENDING'
            """)
                .param("eventId", eventId)
                .update();
    }

    public void scheduleRetry(
            UUID eventId,
            long delaySeconds,
            String error
    ) {
        jdbcClient.sql("""
            UPDATE accounts.outbox_events
            SET attempts = attempts + 1,
                next_retry_at = CURRENT_TIMESTAMP
                    + (:delaySeconds * INTERVAL '1 second'),
                last_error = :error
            WHERE event_id = :eventId
              AND status = 'PENDING'
            """)
                .param("eventId", eventId)
                .param("delaySeconds", delaySeconds)
                .param("error", error)
                .update();
    }

    public void markFailed(UUID eventId, String error) {
        jdbcClient.sql("""
            UPDATE accounts.outbox_events
            SET status = 'FAILED',
                attempts = attempts + 1,
                last_error = :error
            WHERE event_id = :eventId
              AND status = 'PENDING'
            """)
                .param("eventId", eventId)
                .param("error", error)
                .update();
    }
}