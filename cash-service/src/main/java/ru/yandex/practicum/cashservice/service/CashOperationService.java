package ru.yandex.practicum.cashservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.cashservice.client.AccountsClient;
import ru.yandex.practicum.cashservice.dto.AccountsCashRequest;
import ru.yandex.practicum.cashservice.dto.AccountsOperationResponse;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(propagation = Propagation.NEVER)
public class CashOperationService {

    private static final Logger log =
            LoggerFactory.getLogger(CashOperationService.class);

    private final CashOperationRepository repository;
    private final CashOperationTransactionService transactionService;
    private final AccountsClient accountsClient;

    public CashOperationService(
            CashOperationRepository repository,
            CashOperationTransactionService transactionService,
            AccountsClient accountsClient
    ) {
        this.repository = repository;
        this.transactionService = transactionService;
        this.accountsClient = accountsClient;
    }

    public CashOperation execute(CashOperationCommand command) {
        validate(command);

        var operation = transactionService.register(command);

        return process(operation);
    }

    public CashOperation retry(UUID operationId) {
        var operation = findRequired(operationId);

        return process(operation);
    }

    public Optional<CashOperation> findById(
            UUID operationId,
            String login
    ) {
        return repository.findByIdAndLogin(operationId, login);
    }

    private CashOperation process(CashOperation operation) {
        if (operation.status() != CashOperationStatus.PENDING) {
            return operation;
        }

        var request = new AccountsCashRequest(
                operation.operationId(),
                operation.login(),
                operation.operationType(),
                operation.amount()
        );

        AccountsOperationResponse response;

        try {
            response = accountsClient.execute(request);
        } catch (RuntimeException exception) {
            log.warn(
                    "Accounts request failed for operation {}: {}",
                    operation.operationId(),
                    exception.getClass().getSimpleName()
            );

            return keepPending(operation.operationId());
        }

        if (!isValidResponse(operation, response)) {
            log.error(
                    "Invalid Accounts response for operation {}",
                    operation.operationId()
            );

            return keepPending(operation.operationId());
        }

        return switch (response.status()) {
            case COMPLETED -> transactionService.complete(
                    operation.operationId(),
                    response.resultBalance()
            );

            case REJECTED -> transactionService.reject(
                    operation.operationId(),
                    response.errorCode()
            );

            case PENDING -> keepPending(operation.operationId());
        };
    }

    private boolean isValidResponse(
            CashOperation operation,
            AccountsOperationResponse response
    ) {
        if (response == null
                || !operation.operationId().equals(response.operationId())
                || response.status() == null) {
            return false;
        }

        return switch (response.status()) {
            case COMPLETED -> response.resultBalance() != null
                    && response.resultBalance() >= 0
                    && response.errorCode() == null;

            case REJECTED -> response.resultBalance() == null
                    && response.errorCode() != null
                    && !response.errorCode().isBlank()
                    && response.errorCode().length() <= 50;

            case PENDING -> response.resultBalance() == null
                    && response.errorCode() == null;
        };
    }

    private CashOperation keepPending(UUID operationId) {
        repository.touchPending(operationId);

        return findRequired(operationId);
    }

    private CashOperation findRequired(UUID operationId) {
        return repository.findById(operationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Cash operation was not found: " + operationId
                ));
    }

    private void validate(CashOperationCommand command) {
        if (command == null
                || command.operationId() == null
                || command.login() == null
                || command.login().isBlank()
                || command.login().length() > 100
                || command.operationType() == null
                || command.amount() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid cash operation"
            );
        }
    }
}