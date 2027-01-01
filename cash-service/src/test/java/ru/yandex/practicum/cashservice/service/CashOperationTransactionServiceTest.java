package ru.yandex.practicum.cashservice.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import ru.yandex.practicum.cashservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.cashservice.exception.CashOperationConflictException;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class CashOperationTransactionServiceTest {

    @Autowired
    private CashOperationTransactionService service;

    @Autowired
    private CashOperationRepository repository;

    @Autowired
    private OutboxService outboxService;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcClient.sql("DELETE FROM cash.outbox_events").update();
        jdbcClient.sql("DELETE FROM cash.cash_operations").update();
    }

    @Test
    void shouldRegisterPendingOperation() {
        var command = createCommand();

        var operation = service.register(command);

        assertThat(operation.operationId())
                .isEqualTo(command.operationId());

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.PENDING);

        assertThat(operation.resultBalance()).isNull();
        assertThat(operation.errorCode()).isNull();
        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldRegisterSameOperationIdempotently() {
        var command = createCommand();

        var first = service.register(command);
        var second = service.register(command);

        assertThat(second).isEqualTo(first);
        assertThat(countOperations()).isEqualTo(1);
    }

    @Test
    void shouldRejectConflictingOperation() {
        var command = createCommand();

        service.register(command);

        var conflictingCommand = new CashOperationCommand(
                command.operationId(),
                command.login(),
                command.operationType(),
                999
        );

        assertThatThrownBy(() -> service.register(conflictingCommand))
                .isInstanceOf(CashOperationConflictException.class);

        assertThat(countOperations()).isEqualTo(1);

        assertThat(repository.findById(command.operationId())
                .orElseThrow().amount())
                .isEqualTo(command.amount());
    }

    @Test
    void shouldCompleteOperationAndCreateOutboxEvent() {
        var command = createCommand();

        service.register(command);

        var operation = service.complete(
                command.operationId(),
                1500
        );

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.COMPLETED);

        assertThat(operation.resultBalance()).isEqualTo(1500L);
        assertThat(operation.errorCode()).isNull();
        assertThat(countOutboxEvents()).isEqualTo(1);

        var eventType = jdbcClient.sql("""
                SELECT event_type
                FROM cash.outbox_events
                """)
                .query(String.class)
                .single();

        assertThat(eventType)
                .isEqualTo("CASH_OPERATION_COMPLETED");
    }

    @Test
    void shouldNotCreateDuplicateOutboxEvent() {
        var command = createCommand();

        service.register(command);

        var first = service.complete(command.operationId(), 1500);
        var second = service.complete(command.operationId(), 1500);

        assertThat(second).isEqualTo(first);
        assertThat(countOutboxEvents()).isEqualTo(1);
    }

    @Test
    void shouldRejectOperationWithoutOutboxEvent() {
        var command = createCommand();

        service.register(command);

        var operation = service.reject(
                command.operationId(),
                "INSUFFICIENT_FUNDS"
        );

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.REJECTED);

        assertThat(operation.resultBalance()).isNull();

        assertThat(operation.errorCode())
                .isEqualTo("INSUFFICIENT_FUNDS");

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldNotCompleteRejectedOperation() {
        var command = createCommand();

        service.register(command);

        var rejected = service.reject(
                command.operationId(),
                "INSUFFICIENT_FUNDS"
        );

        var result = service.complete(command.operationId(), 1500);

        assertThat(result).isEqualTo(rejected);
        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldNotRejectCompletedOperation() {
        var command = createCommand();

        service.register(command);

        var completed = service.complete(
                command.operationId(),
                1500
        );

        var result = service.reject(
                command.operationId(),
                "INSUFFICIENT_FUNDS"
        );

        assertThat(result).isEqualTo(completed);
        assertThat(countOutboxEvents()).isEqualTo(1);
    }

    @Test
    void shouldRollbackCompletionWhenOutboxInsertFails() {
        var command = createCommand();

        service.register(command);

        jdbcClient.sql("""
                ALTER TABLE cash.outbox_events
                ADD CONSTRAINT chk_test_outbox_failure
                CHECK (event_type <> 'CASH_OPERATION_COMPLETED')
                """).update();

        try {
            assertThatThrownBy(() ->
                    service.complete(command.operationId(), 1500))
                    .isInstanceOf(
                            org.springframework.dao.DataIntegrityViolationException.class
                    );

            var operation = repository.findById(
                    command.operationId()
            ).orElseThrow();

            assertThat(operation.status())
                    .isEqualTo(CashOperationStatus.PENDING);

            assertThat(operation.resultBalance()).isNull();
            assertThat(countOutboxEvents()).isZero();
        } finally {
            jdbcClient.sql("""
                    ALTER TABLE cash.outbox_events
                    DROP CONSTRAINT chk_test_outbox_failure
                    """).update();
        }
    }

    @Test
    void shouldRequireTransactionForOutboxPublishing() {
        var operation = service.register(createCommand());

        assertThatThrownBy(() ->
                outboxService.publishOperationCompleted(operation))
                .isInstanceOf(
                        org.springframework.transaction.IllegalTransactionStateException.class
                );

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldCreateSingleOutboxEventDuringConcurrentCompletion()
            throws Exception {

        var command = createCommand();

        service.register(command);

        var barrier = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return service.complete(command.operationId(), 1500);
            });

            var second = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return service.complete(command.operationId(), 1500);
            });

            assertThat(first.get(10, TimeUnit.SECONDS).status())
                    .isEqualTo(CashOperationStatus.COMPLETED);

            assertThat(second.get(10, TimeUnit.SECONDS).status())
                    .isEqualTo(CashOperationStatus.COMPLETED);
        }

        assertThat(countOperations()).isEqualTo(1);
        assertThat(countOutboxEvents()).isEqualTo(1);
    }

    private CashOperationCommand createCommand() {
        return new CashOperationCommand(
                UUID.randomUUID(),
                "alice",
                CashOperationType.DEPOSIT,
                500
        );
    }

    private long countOperations() {
        return jdbcClient.sql("""
                SELECT COUNT(*) FROM cash.cash_operations
                """)
                .query(Long.class)
                .single();
    }

    private long countOutboxEvents() {
        return jdbcClient.sql("""
                SELECT COUNT(*) FROM cash.outbox_events
                """)
                .query(Long.class)
                .single();
    }
}