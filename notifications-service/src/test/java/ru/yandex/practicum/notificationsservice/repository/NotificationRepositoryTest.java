package ru.yandex.practicum.notificationsservice.repository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import ru.yandex.practicum.notificationsservice.config.PostgresTestConfiguration;

import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class NotificationRepositoryTest {

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM notifications.notifications")
                .update();
    }

    @Test
    void shouldSaveNotification() {
        UUID eventId = UUID.randomUUID();

        boolean saved = repository.trySave(
                eventId,
                "alice",
                "Account profile updated"
        );

        assertThat(saved).isTrue();

        var notification = repository.findById(eventId)
                .orElseThrow();

        assertThat(notification.eventId()).isEqualTo(eventId);
        assertThat(notification.login()).isEqualTo("alice");
        assertThat(notification.message())
                .isEqualTo("Account profile updated");
        assertThat(notification.createdAt()).isNotNull();
    }

    @Test
    void shouldReturnEmptyForUnknownEvent() {
        assertThat(repository.findById(UUID.randomUUID()))
                .isEmpty();
    }

    @Test
    void shouldIgnoreDuplicateEvent() {
        UUID eventId = UUID.randomUUID();

        assertThat(repository.trySave(eventId, "alice", "Message"))
                .isTrue();

        assertThat(repository.trySave(eventId, "alice", "Message"))
                .isFalse();

        assertThat(countNotifications()).isEqualTo(1);
    }

    @Test
    void shouldNotOverwriteExistingNotification() {
        UUID eventId = UUID.randomUUID();

        repository.trySave(eventId, "alice", "Original message");

        boolean saved = repository.trySave(
                eventId,
                "bob",
                "Another message"
        );

        assertThat(saved).isFalse();

        var notification = repository.findById(eventId)
                .orElseThrow();

        assertThat(notification.login()).isEqualTo("alice");
        assertThat(notification.message())
                .isEqualTo("Original message");
        assertThat(countNotifications()).isEqualTo(1);
    }

    @Test
    void shouldSaveDifferentEventsForSameUser() {
        assertThat(repository.trySave(
                UUID.randomUUID(), "alice", "Message"
        )).isTrue();

        assertThat(repository.trySave(
                UUID.randomUUID(), "alice", "Message"
        )).isTrue();

        assertThat(countNotifications()).isEqualTo(2);
    }

    @Test
    void shouldDeduplicateConcurrentRequests() throws Exception {
        UUID eventId = UUID.randomUUID();
        var barrier = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);

        try {
            var first = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return repository.trySave(
                        eventId, "alice", "Message"
                );
            });

            var second = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return repository.trySave(
                        eventId, "alice", "Message"
                );
            });

            assertThat(new Boolean[]{
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)
            }).containsExactlyInAnyOrder(true, false);

            assertThat(countNotifications()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(15, TimeUnit.SECONDS);
        }
    }

    private long countNotifications() {
        return jdbcClient.sql("""
                SELECT COUNT(*)
                FROM notifications.notifications
                """)
                .query(Long.class)
                .single();
    }
}