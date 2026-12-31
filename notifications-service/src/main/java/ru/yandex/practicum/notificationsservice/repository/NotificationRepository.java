package ru.yandex.practicum.notificationsservice.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.notificationsservice.model.Notification;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class NotificationRepository {

    private static final RowMapper<Notification> ROW_MAPPER =
            (rs, rowNum) -> new Notification(
                    rs.getObject("event_id", UUID.class),
                    rs.getString("login"),
                    rs.getString("message"),
                    rs.getObject(
                            "created_at",
                            OffsetDateTime.class
                    ).toInstant()
            );

    private final JdbcClient jdbcClient;

    public NotificationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean trySave(
            UUID eventId,
            String login,
            String message
    ) {
        int affectedRows = jdbcClient.sql("""
                INSERT INTO notifications.notifications (
                    event_id,
                    login,
                    message
                )
                VALUES (
                    :eventId,
                    :login,
                    :message
                )
                ON CONFLICT (event_id) DO NOTHING
                """)
                .param("eventId", eventId)
                .param("login", login)
                .param("message", message)
                .update();

        return affectedRows == 1;
    }

    public Optional<Notification> findById(UUID eventId) {
        return jdbcClient.sql("""
                SELECT event_id,
                       login,
                       message,
                       created_at
                FROM notifications.notifications
                WHERE event_id = :eventId
                """)
                .param("eventId", eventId)
                .query(ROW_MAPPER)
                .optional();
    }
}