package ru.yandex.practicum.cashservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationCompletedEvent;
import ru.yandex.practicum.common.outbox.repository.OutboxRepository;

import java.util.UUID;

@Service
public class OutboxService {

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxService(
            OutboxRepository repository,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publishOperationCompleted(CashOperation operation) {
        var message = switch (operation.operationType()) {
            case DEPOSIT -> "Account replenished by " + operation.amount();
            case WITHDRAW -> "Cash withdrawn: " + operation.amount();
        };

        var event = new CashOperationCompletedEvent(
                operation.operationId(),
                operation.login(),
                message
        );

        try {
            repository.save(
                    UUID.randomUUID(),
                    "CASH_OPERATION_COMPLETED",
                    operation.login(),
                    objectMapper.writeValueAsString(event)
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Failed to serialize cash operation event",
                    exception
            );
        }
    }
}