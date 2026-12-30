package ru.yandex.practicum.accountsservice.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.accountsservice.model.*;
import ru.yandex.practicum.accountsservice.repository.AccountRepository;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@ActiveProfiles("test")
class AccountOperationServiceTest {

    @Autowired
    private AccountOperationService operationService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("""
                DELETE FROM accounts.account_operations
                """).update();

        jdbcClient.sql("""
                DELETE FROM accounts.accounts
                """).update();

        LocalDate birthdate = LocalDate.of(1995, 1, 1);

        accountRepository.saveProfile(
                "alice", "Alice", birthdate
        );

        accountRepository.saveProfile(
                "bob", "Bob", birthdate
        );

        accountRepository.updateBalance("alice", 1000L);
        accountRepository.updateBalance("bob", 500L);
    }

    @AfterEach
    void tearDown() {
        jdbcClient.sql(
                "DELETE FROM accounts.account_operations"
        ).update();

        jdbcClient.sql(
                "DELETE FROM accounts.accounts"
        ).update();
    }

    @Test
    void shouldDepositMoney() {
        AccountOperation result = operationService.execute(
                command(OperationType.DEPOSIT, "alice", null, 300)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.COMPLETED);

        assertThat(result.resultBalance()).isEqualTo(1300L);
        assertThat(balance("alice")).isEqualTo(1300L);
    }

    @Test
    void shouldWithdrawMoney() {
        AccountOperation result = operationService.execute(
                command(OperationType.WITHDRAW, "alice", null, 300)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.COMPLETED);

        assertThat(balance("alice")).isEqualTo(700L);
    }

    @Test
    void shouldRejectInsufficientFunds() {
        AccountOperation result = operationService.execute(
                command(OperationType.WITHDRAW, "alice", null, 1500)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.REJECTED);

        assertThat(result.errorCode())
                .isEqualTo("INSUFFICIENT_FUNDS");

        assertThat(balance("alice")).isEqualTo(1000L);
    }

    @Test
    void shouldTransferMoney() {
        AccountOperation result = operationService.execute(
                command(OperationType.TRANSFER, "alice", "bob", 400)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.COMPLETED);

        assertThat(balance("alice")).isEqualTo(600L);
        assertThat(balance("bob")).isEqualTo(900L);
    }

    @Test
    void shouldRejectTransferToMissingAccount() {
        AccountOperation result = operationService.execute(
                command(OperationType.TRANSFER, "alice", "unknown", 400)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.REJECTED);

        assertThat(result.errorCode())
                .isEqualTo("RECIPIENT_NOT_FOUND");

        assertThat(balance("alice")).isEqualTo(1000L);
    }

    @Test
    void shouldNotExecuteSameOperationTwice() {
        OperationCommand command = command(
                OperationType.WITHDRAW, "alice", null, 300
        );

        AccountOperation first =
                operationService.execute(command);

        AccountOperation second =
                operationService.execute(command);

        assertThat(second).isEqualTo(first);
        assertThat(balance("alice")).isEqualTo(700L);
    }

    @Test
    void shouldRejectSameIdWithDifferentParameters() {
        OperationCommand original = command(
                OperationType.WITHDRAW, "alice", null, 300
        );

        operationService.execute(original);

        OperationCommand conflicting = new OperationCommand(
                original.operationId(),
                OperationType.WITHDRAW,
                "alice",
                null,
                500
        );

        assertThatThrownBy(() ->
                operationService.execute(conflicting))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(balance("alice")).isEqualTo(700L);
    }

    @Test
    void shouldPreserveRejectedOperationResult() {
        OperationCommand withdrawal = command(
                OperationType.WITHDRAW, "alice", null, 1500
        );

        AccountOperation first =
                operationService.execute(withdrawal);

        operationService.execute(
                command(OperationType.DEPOSIT, "alice", null, 1000)
        );

        AccountOperation second =
                operationService.execute(withdrawal);

        assertThat(first.status())
                .isEqualTo(OperationStatus.REJECTED);

        assertThat(second).isEqualTo(first);
        assertThat(balance("alice")).isEqualTo(2000L);
    }

    @Test
    void shouldRejectBalanceOverflow() {
        accountRepository.updateBalance(
                "alice", Long.MAX_VALUE
        );

        AccountOperation result = operationService.execute(
                command(OperationType.DEPOSIT, "alice", null, 1)
        );

        assertThat(result.status())
                .isEqualTo(OperationStatus.REJECTED);

        assertThat(result.errorCode())
                .isEqualTo("BALANCE_OVERFLOW");

        assertThat(balance("alice"))
                .isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void shouldPreventConcurrentOverspending() throws Exception {
        OperationCommand first = command(
                OperationType.WITHDRAW, "alice", null, 800
        );

        OperationCommand second = command(
                OperationType.WITHDRAW, "alice", null, 800
        );

        AccountOperation[] results =
                executeConcurrently(first, second);

        assertThat(results)
                .extracting(AccountOperation::status)
                .containsExactlyInAnyOrder(
                        OperationStatus.COMPLETED,
                        OperationStatus.REJECTED
                );

        assertThat(balance("alice")).isEqualTo(200L);
    }

    @Test
    void shouldHandleConcurrentDuplicateRequests() throws Exception {
        OperationCommand command = command(
                OperationType.WITHDRAW, "alice", null, 300
        );

        AccountOperation[] results =
                executeConcurrently(command, command);

        assertThat(results[0].status())
                .isEqualTo(OperationStatus.COMPLETED);

        assertThat(results[0]).isEqualTo(results[1]);

        assertThat(balance("alice")).isEqualTo(700L);
    }

    @Test
    void shouldHandleOppositeTransfers() throws Exception {
        OperationCommand first = command(
                OperationType.TRANSFER, "alice", "bob", 300
        );

        OperationCommand second = command(
                OperationType.TRANSFER, "bob", "alice", 200
        );

        AccountOperation[] results =
                executeConcurrently(first, second);

        assertThat(results)
                .extracting(AccountOperation::status)
                .containsOnly(OperationStatus.COMPLETED);

        assertThat(balance("alice")).isEqualTo(900L);
        assertThat(balance("bob")).isEqualTo(600L);
    }

    @Test
    void shouldRollbackTransferOnTechnicalFailure() {
        OperationCommand command = command(
                OperationType.TRANSFER,
                "alice",
                "bob",
                400
        );

        jdbcClient.sql("""
            ALTER TABLE accounts.accounts
            ADD CONSTRAINT test_bob_balance_limit
            CHECK (login <> 'bob' OR balance <= 500)
            """).update();

        try {
            assertThatThrownBy(() ->
                    operationService.execute(command))
                    .isInstanceOf(
                            DataIntegrityViolationException.class
                    );

            assertThat(balance("alice")).isEqualTo(1000L);
            assertThat(balance("bob")).isEqualTo(500L);

            Long operationCount = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM accounts.account_operations
                WHERE operation_id = :operationId
                """)
                    .param("operationId", command.operationId())
                    .query(Long.class)
                    .single();

            assertThat(operationCount).isZero();

        } finally {
            jdbcClient.sql("""
                ALTER TABLE accounts.accounts
                DROP CONSTRAINT test_bob_balance_limit
                """).update();
        }

        AccountOperation result =
                operationService.execute(command);

        assertThat(result.status())
                .isEqualTo(OperationStatus.COMPLETED);

        assertThat(balance("alice")).isEqualTo(600L);
        assertThat(balance("bob")).isEqualTo(900L);
    }

    private OperationCommand command(
            OperationType type,
            String source,
            String recipient,
            long amount
    ) {
        return new OperationCommand(
                UUID.randomUUID(),
                type,
                source,
                recipient,
                amount
        );
    }

    private long balance(String login) {
        return accountRepository.findByLogin(login)
                .orElseThrow()
                .balance();
    }

    private AccountOperation[] executeConcurrently(
            OperationCommand first,
            OperationCommand second
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CyclicBarrier barrier = new CyclicBarrier(2);

        try {
            Future<AccountOperation> firstFuture =
                    executor.submit(() -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return operationService.execute(first);
                    });

            Future<AccountOperation> secondFuture =
                    executor.submit(() -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return operationService.execute(second);
                    });

            return new AccountOperation[]{
                    firstFuture.get(10, TimeUnit.SECONDS),
                    secondFuture.get(10, TimeUnit.SECONDS)
            };
        } finally {
            executor.shutdownNow();
        }
    }
}