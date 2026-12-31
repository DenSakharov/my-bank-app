package ru.yandex.practicum.notificationsservice.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.yandex.practicum.notificationsservice.dto.NotificationRequest;
import ru.yandex.practicum.notificationsservice.exception.NotificationConflictException;
import ru.yandex.practicum.notificationsservice.model.Notification;
import ru.yandex.practicum.notificationsservice.repository.NotificationRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository repository;

    @InjectMocks
    private NotificationService service;

    private final UUID eventId = UUID.randomUUID();

    private final NotificationRequest request =
            new NotificationRequest(
                    eventId,
                    "alice",
                    "Account profile updated"
            );

    @Test
    void shouldSaveNewNotification() {
        when(repository.trySave(
                eventId, request.login(), request.message()
        )).thenReturn(true);

        service.receive(request);

        verify(repository).trySave(
                eventId, request.login(), request.message()
        );

        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldIgnoreIdenticalDuplicate() {
        mockExistingNotification(
                request.login(),
                request.message()
        );

        assertThatCode(() -> service.receive(request))
                .doesNotThrowAnyException();

        verify(repository).findById(eventId);
    }

    @Test
    void shouldRejectDuplicateWithDifferentLogin() {
        mockExistingNotification(
                "bob",
                request.message()
        );

        assertThatThrownBy(() -> service.receive(request))
                .isInstanceOf(NotificationConflictException.class);
    }

    @Test
    void shouldRejectDuplicateWithDifferentMessage() {
        mockExistingNotification(
                request.login(),
                "Different message"
        );

        assertThatThrownBy(() -> service.receive(request))
                .isInstanceOf(NotificationConflictException.class);
    }

    @Test
    void shouldFailWhenExistingNotificationCannotBeFound() {
        when(repository.trySave(
                eventId, request.login(), request.message()
        )).thenReturn(false);

        when(repository.findById(eventId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.receive(request))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldPropagateRepositoryFailure() {
        when(repository.trySave(
                eventId, request.login(), request.message()
        )).thenThrow(new IllegalStateException(
                "Database unavailable"
        ));

        assertThatThrownBy(() -> service.receive(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Database unavailable");

        verifyNoMoreInteractions(repository);
    }

    private void mockExistingNotification(
            String login,
            String message
    ) {
        when(repository.trySave(
                eventId, request.login(), request.message()
        )).thenReturn(false);

        when(repository.findById(eventId))
                .thenReturn(Optional.of(
                        new Notification(
                                eventId,
                                login,
                                message,
                                Instant.now()
                        )
                ));
    }
}