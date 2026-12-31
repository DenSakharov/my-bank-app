package ru.yandex.practicum.cashservice.repository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import ru.yandex.practicum.cashservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class CashOperationRepositoryTest {

    @Autowired
    private CashOperationRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcClient.sql("DELETE FROM cash.cash_operations")
                .update();
    }

    @Test
    void shouldCreatePendingOperation() {
        var command = createCommand();

        assertThat(repository.tryCreate(command)).isTrue();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.operationId())
                .isEqualTo(command.operationId());
        assertThat(operation.login()).isEqualTo(command.login());
        assertThat(operation.operationType())
                .isEqualTo(command.operationType());
        assertThat(operation.amount()).isEqualTo(command.amount());
        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.PENDING);
        assertThat(operation.resultBalance()).isNull();
        assertThat(operation.errorCode()).isNull();
        assertThat(operation.createdAt()).isNotNull();
        assertThat(operation.updatedAt()).isNotNull();
    }

    @Test
    void shouldReturnEmptyForUnknownOperation() {
        assertThat(repository.findById(UUID.randomUUID()))
                .isEmpty();
    }

    @Test
    void shouldNotCreateDuplicateOperation() {
        var command = createCommand();

        assertThat(repository.tryCreate(command)).isTrue();
        assertThat(repository.tryCreate(command)).isFalse();

        assertThat(countOperations()).isEqualTo(1);
    }

    @Test
    void shouldPreserveOriginalOperationOnConflict() {
        var command = createCommand();

        repository.tryCreate(command);

        var conflictingCommand = new CashOperationCommand(
                command.operationId(),
                "bob",
                CashOperationType.WITHDRAW,
                900
        );

        assertThat(repository.tryCreate(conflictingCommand))
                .isFalse();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.login()).isEqualTo("alice");
        assertThat(operation.operationType())
                .isEqualTo(CashOperationType.DEPOSIT);
        assertThat(operation.amount()).isEqualTo(500);
    }

    @Test
    void shouldFindOperationOnlyForItsOwner() {
        var command = createCommand();
        repository.tryCreate(command);

        assertThat(repository.findByIdAndLogin(
                command.operationId(), "alice"
        )).isPresent();

        assertThat(repository.findByIdAndLogin(
                command.operationId(), "bob"
        )).isEmpty();
    }

    @Test
    void shouldCompletePendingOperation() {
        var command = createCommand();
        repository.tryCreate(command);

        assertThat(repository.complete(command.operationId(), 1500))
                .isTrue();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.COMPLETED);
        assertThat(operation.resultBalance()).isEqualTo(1500L);
        assertThat(operation.errorCode()).isNull();
    }

    @Test
    void shouldRejectPendingOperation() {
        var command = createCommand();
        repository.tryCreate(command);

        assertThat(repository.reject(
                command.operationId(), "INSUFFICIENT_FUNDS"
        )).isTrue();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.REJECTED);
        assertThat(operation.resultBalance()).isNull();
        assertThat(operation.errorCode())
                .isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void shouldNotModifyCompletedOperation() {
        var command = createCommand();
        repository.tryCreate(command);
        repository.complete(command.operationId(), 1500);

        assertThat(repository.complete(command.operationId(), 2000))
                .isFalse();

        assertThat(repository.reject(
                command.operationId(), "ACCOUNT_NOT_FOUND"
        )).isFalse();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.COMPLETED);
        assertThat(operation.resultBalance()).isEqualTo(1500L);
    }

    @Test
    void shouldNotModifyRejectedOperation() {
        var command = createCommand();
        repository.tryCreate(command);
        repository.reject(command.operationId(), "ACCOUNT_NOT_FOUND");

        assertThat(repository.complete(command.operationId(), 1500))
                .isFalse();

        assertThat(repository.reject(
                command.operationId(), "INSUFFICIENT_FUNDS"
        )).isFalse();

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.REJECTED);
        assertThat(operation.errorCode())
                .isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void shouldReturnOnlyPendingOperations() {
        var pending = createCommand();
        var completed = createCommand();
        var rejected = createCommand();

        repository.tryCreate(pending);
        repository.tryCreate(completed);
        repository.tryCreate(rejected);

        repository.complete(completed.operationId(), 1500);
        repository.reject(rejected.operationId(), "ACCOUNT_NOT_FOUND");

        assertThat(repository.findPending(20))
                .extracting(CashOperation::operationId)
                .containsExactly(pending.operationId());
    }

    @Test
    void shouldRespectPendingBatchLimit() {
        repository.tryCreate(createCommand());
        repository.tryCreate(createCommand());
        repository.tryCreate(createCommand());

        assertThat(repository.findPending(2)).hasSize(2);
    }

    @Test
    void shouldMoveRetriedOperationToEndOfQueue() {
        var first = createCommand();
        var second = createCommand();

        repository.tryCreate(first);
        repository.tryCreate(second);

        jdbcClient.sql("""
                UPDATE cash.cash_operations
                SET updated_at = CURRENT_TIMESTAMP - INTERVAL '2 hours'
                WHERE operation_id = :operationId
                """)
                .param("operationId", first.operationId())
                .update();

        jdbcClient.sql("""
                UPDATE cash.cash_operations
                SET updated_at = CURRENT_TIMESTAMP - INTERVAL '1 hour'
                WHERE operation_id = :operationId
                """)
                .param("operationId", second.operationId())
                .update();

        assertThat(repository.findPending(20))
                .extracting(CashOperation::operationId)
                .containsExactly(
                        first.operationId(),
                        second.operationId()
                );

        repository.touchPending(first.operationId());

        assertThat(repository.findPending(20))
                .extracting(CashOperation::operationId)
                .containsExactly(
                        second.operationId(),
                        first.operationId()
                );
    }

    @Test
    void shouldAllowOnlyOneConcurrentCompletion() throws Exception {
        var command = createCommand();
        repository.tryCreate(command);

        var barrier = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return repository.complete(command.operationId(), 1500);
            });

            var second = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return repository.complete(command.operationId(), 1500);
            });

            assertThat(List.of(
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(true, false);
        }

        var operation = repository.findById(command.operationId())
                .orElseThrow();

        assertThat(operation.status())
                .isEqualTo(CashOperationStatus.COMPLETED);
        assertThat(operation.resultBalance()).isEqualTo(1500L);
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
                SELECT COUNT(*)
                FROM cash.cash_operations
                """)
                .query(Long.class)
                .single();
    }
}