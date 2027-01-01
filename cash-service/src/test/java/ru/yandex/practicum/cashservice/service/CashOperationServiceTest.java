package ru.yandex.practicum.cashservice.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ru.yandex.practicum.cashservice.client.AccountsClient;
import ru.yandex.practicum.cashservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.cashservice.dto.AccountsCashRequest;
import ru.yandex.practicum.cashservice.dto.AccountsOperationResponse;
import ru.yandex.practicum.cashservice.exception.CashOperationConflictException;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class CashOperationServiceTest {

    @Autowired
    private CashOperationService service;

    @Autowired
    private CashOperationRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @MockitoBean
    private AccountsClient accountsClient;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcClient.sql("DELETE FROM cash.outbox_events").update();
        jdbcClient.sql("DELETE FROM cash.cash_operations").update();
    }

    @Test
    void shouldExecuteDeposit() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(completed(command.operationId()));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.COMPLETED);

        assertThat(result.resultBalance()).isEqualTo(1500L);
        assertThat(countOutboxEvents()).isEqualTo(1);

        verify(accountsClient).execute(toRequest(command));
    }

    @Test
    void shouldExecuteWithdrawal() {
        var command = new CashOperationCommand(
                UUID.randomUUID(),
                "alice",
                CashOperationType.WITHDRAW,
                500
        );

        when(accountsClient.execute(any()))
                .thenReturn(new AccountsOperationResponse(
                        command.operationId(),
                        CashOperationStatus.COMPLETED,
                        500L,
                        null
                ));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.COMPLETED);

        assertThat(result.resultBalance()).isEqualTo(500L);
        assertThat(countOutboxEvents()).isEqualTo(1);

        verify(accountsClient).execute(toRequest(command));
    }

    @Test
    void shouldHandleBusinessRejection() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(new AccountsOperationResponse(
                        command.operationId(),
                        CashOperationStatus.REJECTED,
                        null,
                        "INSUFFICIENT_FUNDS"
                ));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.REJECTED);

        assertThat(result.errorCode())
                .isEqualTo("INSUFFICIENT_FUNDS");

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldKeepOperationPendingWhenAccountsUnavailable() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenThrow(new IllegalStateException(
                        "Accounts unavailable"
                ));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.PENDING);

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldRecoverPendingOperationWithSameOperationId() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenThrow(new IllegalStateException(
                        "Response lost"
                ))
                .thenReturn(completed(command.operationId()));

        var first = service.execute(command);

        assertThat(first.status())
                .isEqualTo(CashOperationStatus.PENDING);

        var recovered = service.retry(command.operationId());

        assertThat(recovered.status())
                .isEqualTo(CashOperationStatus.COMPLETED);

        assertThat(countOutboxEvents()).isEqualTo(1);

        verify(accountsClient, times(2))
                .execute(toRequest(command));
    }

    @Test
    void shouldNotCallAccountsAgainForCompletedOperation() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(completed(command.operationId()));

        var first = service.execute(command);
        var second = service.execute(command);
        var third = service.retry(command.operationId());

        assertThat(second).isEqualTo(first);
        assertThat(third).isEqualTo(first);

        verify(accountsClient, times(1))
                .execute(any());

        assertThat(countOutboxEvents()).isEqualTo(1);
    }

    @Test
    void shouldRejectConflictingCommandBeforeRemoteCall() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(completed(command.operationId()));

        service.execute(command);

        var conflicting = new CashOperationCommand(
                command.operationId(),
                command.login(),
                command.operationType(),
                999
        );

        assertThatThrownBy(() -> service.execute(conflicting))
                .isInstanceOf(CashOperationConflictException.class);

        verify(accountsClient, times(1))
                .execute(any());
    }

    @Test
    void shouldKeepPendingWhenResponseContainsWrongOperationId() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(completed(UUID.randomUUID()));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.PENDING);

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldKeepPendingWhenCompletedResponseHasNoBalance() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(new AccountsOperationResponse(
                        command.operationId(),
                        CashOperationStatus.COMPLETED,
                        null,
                        null
                ));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.PENDING);

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldKeepPendingWhenAccountsReturnsPending() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(new AccountsOperationResponse(
                        command.operationId(),
                        CashOperationStatus.PENDING,
                        null,
                        null
                ));

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.PENDING);

        assertThat(countOutboxEvents()).isZero();
    }

    @Test
    void shouldCallAccountsOutsideTransaction() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenAnswer(invocation -> {
                    assertThat(
                            TransactionSynchronizationManager
                                    .isActualTransactionActive()
                    ).isFalse();

                    var persisted = repository
                            .findById(command.operationId())
                            .orElseThrow();

                    assertThat(persisted.status())
                            .isEqualTo(CashOperationStatus.PENDING);

                    return completed(command.operationId());
                });

        var result = service.execute(command);

        assertThat(result.status())
                .isEqualTo(CashOperationStatus.COMPLETED);
    }

    @Test
    void shouldReturnOperationOnlyToItsOwner() {
        var command = createCommand();

        when(accountsClient.execute(any()))
                .thenReturn(completed(command.operationId()));

        service.execute(command);

        assertThat(service.findById(
                command.operationId(), "alice"
        )).isPresent();

        assertThat(service.findById(
                command.operationId(), "bob"
        )).isEmpty();
    }

    @Test
    void shouldRejectInvalidAmountBeforeRemoteCall() {
        var command = new CashOperationCommand(
                UUID.randomUUID(),
                "alice",
                CashOperationType.DEPOSIT,
                0
        );

        assertThatThrownBy(() -> service.execute(command))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(repository.findById(command.operationId()))
                .isEmpty();

        verifyNoInteractions(accountsClient);
    }

    private CashOperationCommand createCommand() {
        return new CashOperationCommand(
                UUID.randomUUID(),
                "alice",
                CashOperationType.DEPOSIT,
                500
        );
    }

    private AccountsCashRequest toRequest(
            CashOperationCommand command
    ) {
        return new AccountsCashRequest(
                command.operationId(),
                command.login(),
                command.operationType(),
                command.amount()
        );
    }

    private AccountsOperationResponse completed(UUID operationId) {
        return new AccountsOperationResponse(
                operationId,
                CashOperationStatus.COMPLETED,
                1500L,
                null
        );
    }

    private long countOutboxEvents() {
        return jdbcClient.sql("""
                SELECT COUNT(*) FROM cash.outbox_events
                """)
                .query(Long.class)
                .single();
    }
}