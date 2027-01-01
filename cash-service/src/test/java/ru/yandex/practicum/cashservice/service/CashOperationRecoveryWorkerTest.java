package ru.yandex.practicum.cashservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class CashOperationRecoveryWorkerTest {

    private CashOperationRepository repository;
    private CashOperationService operationService;
    private CashOperationRecoveryWorker worker;

    @BeforeEach
    void setUp() {
        repository = mock(CashOperationRepository.class);
        operationService = mock(CashOperationService.class);

        worker = new CashOperationRecoveryWorker(
                repository,
                operationService
        );
    }

    @Test
    void shouldDoNothingWhenNoPendingOperations() {
        when(repository.findPending(20))
                .thenReturn(List.of());

        worker.recover();

        verify(repository).findPending(20);
        verifyNoInteractions(operationService);
    }

    @Test
    void shouldRetryPendingOperation() {
        var operation = createPendingOperation();

        when(repository.findPending(20))
                .thenReturn(List.of(operation));

        worker.recover();

        verify(operationService)
                .retry(operation.operationId());
    }

    @Test
    void shouldRetryAllPendingOperations() {
        var first = createPendingOperation();
        var second = createPendingOperation();
        var third = createPendingOperation();

        when(repository.findPending(20))
                .thenReturn(List.of(first, second, third));

        worker.recover();

        var order = inOrder(operationService);

        order.verify(operationService)
                .retry(first.operationId());

        order.verify(operationService)
                .retry(second.operationId());

        order.verify(operationService)
                .retry(third.operationId());

        order.verifyNoMoreInteractions();
    }

    @Test
    void shouldContinueWhenOperationRecoveryFails() {
        var first = createPendingOperation();
        var second = createPendingOperation();

        when(repository.findPending(20))
                .thenReturn(List.of(first, second));

        when(operationService.retry(first.operationId()))
                .thenThrow(new IllegalStateException(
                        "Recovery failed"
                ));

        worker.recover();

        verify(operationService)
                .retry(first.operationId());

        verify(operationService)
                .retry(second.operationId());
    }

    @Test
    void shouldRetryStillPendingOperationOnNextPoll() {
        var operation = createPendingOperation();

        when(repository.findPending(20))
                .thenReturn(List.of(operation));

        when(operationService.retry(operation.operationId()))
                .thenReturn(operation);

        worker.recover();
        worker.recover();

        verify(repository, times(2))
                .findPending(20);

        verify(operationService, times(2))
                .retry(operation.operationId());
    }

    private CashOperation createPendingOperation() {
        var now = Instant.now();

        return new CashOperation(
                UUID.randomUUID(),
                "alice",
                CashOperationType.DEPOSIT,
                500,
                CashOperationStatus.PENDING,
                null,
                null,
                now,
                now
        );
    }
}