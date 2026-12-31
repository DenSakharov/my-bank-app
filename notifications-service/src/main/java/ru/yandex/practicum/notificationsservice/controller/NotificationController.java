package ru.yandex.practicum.notificationsservice.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.yandex.practicum.notificationsservice.dto.NotificationRequest;
import ru.yandex.practicum.notificationsservice.service.NotificationService;

@RestController
@RequestMapping("/internal/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(
            NotificationService notificationService
    ) {
        this.notificationService = notificationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(
            @Valid @RequestBody NotificationRequest request
    ) {
        notificationService.receive(request);
    }
}