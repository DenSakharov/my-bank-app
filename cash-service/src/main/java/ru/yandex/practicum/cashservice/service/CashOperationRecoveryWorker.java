package ru.yandex.practicum.cashservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

public class CashOperationRecoveryWorker {

    private static final Logger log =
            LoggerFactory.getLogger(CashOperationRecoveryWorker.class);

    private static final int BATCH_SIZE = 20;

    private final CashOperationRepository repository;
    private final CashOperationService operationService;

    public CashOperationRecoveryWorker(
            CashOperationRepository repository,
            CashOperationService operationService
    ) {
        this.repository = repository;
        this.operationService = operationService;
    }

    @Scheduled(
            fixedDelayString = "${app.recovery.poll-interval-ms:5000}",
            initialDelayString = "${app.recovery.initial-delay-ms:10000}"
    )
    public void recover() {
        var operations = repository.findPending(BATCH_SIZE);

        for (var operation : operations) {
            try {
                operationService.retry(operation.operationId());
            } catch (RuntimeException exception) {
                log.error(
                        "Failed to recover cash operation {}",
                        operation.operationId(),
                        exception
                );
            }
        }
    }
}