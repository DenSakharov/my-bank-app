package ru.yandex.practicum.accountsservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.accountsservice.model.AccountProfileUpdatedEvent;
import ru.yandex.practicum.accountsservice.repository.OutboxRepository;

import java.util.UUID;

@Service
public class OutboxService {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(
            OutboxRepository outboxRepository,
            ObjectMapper objectMapper
    ) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publishProfileUpdated(String login) {
        var event = new AccountProfileUpdatedEvent(
                login,
                "Account profile updated"
        );

        outboxRepository.save(
                UUID.randomUUID(),
                "ACCOUNT_PROFILE_UPDATED",
                login,
                serialize(event)
        );
    }

    private String serialize(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Failed to serialize outbox event",
                    exception
            );
        }
    }
}