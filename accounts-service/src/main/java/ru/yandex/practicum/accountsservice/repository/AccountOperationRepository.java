package ru.yandex.practicum.accountsservice.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.accountsservice.model.AccountOperation;
import ru.yandex.practicum.accountsservice.model.OperationCommand;
import ru.yandex.practicum.accountsservice.model.OperationStatus;
import ru.yandex.practicum.accountsservice.model.OperationType;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AccountOperationRepository {

    private static final RowMapper<AccountOperation> ROW_MAPPER =
            (rs, rowNum) -> new AccountOperation(
                    rs.getObject("operation_id", UUID.class),
                    OperationType.valueOf(
                            rs.getString("operation_type")
                    ),
                    rs.getString("source_login"),
                    rs.getString("recipient_login"),
                    rs.getLong("amount"),
                    OperationStatus.valueOf(
                            rs.getString("status")
                    ),
                    rs.getObject("result_balance", Long.class),
                    rs.getString("error_code"),
                    rs.getObject(
                            "created_at", OffsetDateTime.class
                    ).toInstant()
            );

    private final JdbcClient jdbcClient;

    public AccountOperationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean tryCreate(OperationCommand command) {
        int affectedRows = jdbcClient.sql("""
                INSERT INTO accounts.account_operations (
                    operation_id,
                    operation_type,
                    source_login,
                    recipient_login,
                    amount,
                    status
                )
                VALUES (
                    :operationId,
                    :operationType,
                    :sourceLogin,
                    :recipientLogin,
                    :amount,
                    'PENDING'
                )
                ON CONFLICT (operation_id) DO NOTHING
                """)
                .param("operationId", command.operationId())
                .param("operationType", command.operationType().name())
                .param("sourceLogin", command.sourceLogin())
                .param("recipientLogin", command.recipientLogin())
                .param("amount", command.amount())
                .update();

        return affectedRows == 1;
    }

    public Optional<AccountOperation> findById(UUID operationId) {
        return jdbcClient.sql("""
                SELECT operation_id,
                       operation_type,
                       source_login,
                       recipient_login,
                       amount,
                       status,
                       result_balance,
                       error_code,
                       created_at
                FROM accounts.account_operations
                WHERE operation_id = :operationId
                """)
                .param("operationId", operationId)
                .query(ROW_MAPPER)
                .optional();
    }

    public void complete(UUID operationId, long resultBalance) {
        int affectedRows = jdbcClient.sql("""
                UPDATE accounts.account_operations
                SET status = 'COMPLETED',
                    result_balance = :resultBalance,
                    error_code = NULL
                WHERE operation_id = :operationId
                  AND status = 'PENDING'
                """)
                .param("operationId", operationId)
                .param("resultBalance", resultBalance)
                .update();

        ensureUpdated(affectedRows);
    }

    public void reject(UUID operationId, String errorCode) {
        int affectedRows = jdbcClient.sql("""
                UPDATE accounts.account_operations
                SET status = 'REJECTED',
                    result_balance = NULL,
                    error_code = :errorCode
                WHERE operation_id = :operationId
                  AND status = 'PENDING'
                """)
                .param("operationId", operationId)
                .param("errorCode", errorCode)
                .update();

        ensureUpdated(affectedRows);
    }


    private void ensureUpdated(int affectedRows) {
        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Operation is missing or already finalized"
            );
        }
    }
}