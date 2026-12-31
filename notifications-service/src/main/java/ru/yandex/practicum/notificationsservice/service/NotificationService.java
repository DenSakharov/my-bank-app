package ru.yandex.practicum.notificationsservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.notificationsservice.dto.NotificationRequest;
import ru.yandex.practicum.notificationsservice.exception.NotificationConflictException;
import ru.yandex.practicum.notificationsservice.repository.NotificationRepository;

@Service
public class NotificationService {

    private static final Logger log =
            LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void receive(NotificationRequest request) {
        boolean saved = repository.trySave(
                request.eventId(),
                request.login(),
                request.message()
        );

        if (saved) {
            log.info(
                    "Notification received: eventId={}, login={}, message={}",
                    request.eventId(),
                    request.login(),
                    request.message()
            );

            return;
        }

        var existing = repository.findById(request.eventId())
                .orElseThrow(() -> new IllegalStateException(
                        "Existing notification was not found"
                ));

        if (!existing.login().equals(request.login())
                || !existing.message().equals(request.message())) {
            throw new NotificationConflictException(request.eventId());
        }

        log.debug(
                "Duplicate notification ignored: eventId={}",
                request.eventId()
        );
    }
}