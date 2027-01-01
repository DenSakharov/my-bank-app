package ru.yandex.practicum.cashservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.cashservice.exception.CashOperationConflictException;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

import java.util.UUID;

@Service
public class CashOperationTransactionService {

    private final CashOperationRepository repository;
    private final OutboxService outboxService;

    public CashOperationTransactionService(
            CashOperationRepository repository,
            OutboxService outboxService
    ) {
        this.repository = repository;
        this.outboxService = outboxService;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public CashOperation register(CashOperationCommand command) {
        repository.tryCreate(command);

        var operation = findRequired(command.operationId());

        if (!matches(operation, command)) {
            throw new CashOperationConflictException(
                    command.operationId()
            );
        }

        return operation;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public CashOperation complete(
            UUID operationId,
            long resultBalance
    ) {
        boolean updated = repository.complete(
                operationId,
                resultBalance
        );

        var operation = findRequired(operationId);

        if (updated) {
            outboxService.publishOperationCompleted(operation);
        }

        return operation;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public CashOperation reject(
            UUID operationId,
            String errorCode
    ) {
        repository.reject(operationId, errorCode);

        return findRequired(operationId);
    }

    private CashOperation findRequired(UUID operationId) {
        return repository.findById(operationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Cash operation was not found: " + operationId
                ));
    }

    private boolean matches(
            CashOperation operation,
            CashOperationCommand command
    ) {
        return operation.login().equals(command.login())
                && operation.operationType() == command.operationType()
                && operation.amount() == command.amount();
    }
}