package ru.yandex.practicum.cashservice.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.cashservice.model.CashOperation;
import ru.yandex.practicum.cashservice.model.CashOperationCommand;
import ru.yandex.practicum.cashservice.model.CashOperationStatus;
import ru.yandex.practicum.cashservice.model.CashOperationType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CashOperationRepository {

    private static final RowMapper<CashOperation> ROW_MAPPER =
            (rs, rowNum) -> new CashOperation(
                    rs.getObject("operation_id", UUID.class),
                    rs.getString("login"),
                    CashOperationType.valueOf(
                            rs.getString("operation_type")
                    ),
                    rs.getLong("amount"),
                    CashOperationStatus.valueOf(
                            rs.getString("status")
                    ),
                    rs.getObject("result_balance", Long.class),
                    rs.getString("error_code"),
                    rs.getObject(
                            "created_at", OffsetDateTime.class
                    ).toInstant(),
                    rs.getObject(
                            "updated_at", OffsetDateTime.class
                    ).toInstant()
            );

    private final JdbcClient jdbcClient;

    public CashOperationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean tryCreate(CashOperationCommand command) {
        return jdbcClient.sql("""
                INSERT INTO cash.cash_operations
                    (operation_id, login, operation_type, amount)
                VALUES
                    (:operationId, :login, :operationType, :amount)
                ON CONFLICT (operation_id) DO NOTHING
                """)
                .param("operationId", command.operationId())
                .param("login", command.login())
                .param("operationType", command.operationType().name())
                .param("amount", command.amount())
                .update() == 1;
    }

    public Optional<CashOperation> findById(UUID operationId) {
        return jdbcClient.sql("""
                SELECT *
                FROM cash.cash_operations
                WHERE operation_id = :operationId
                """)
                .param("operationId", operationId)
                .query(ROW_MAPPER)
                .optional();
    }

    public Optional<CashOperation> findByIdAndLogin(
            UUID operationId,
            String login
    ) {
        return jdbcClient.sql("""
                SELECT *
                FROM cash.cash_operations
                WHERE operation_id = :operationId
                  AND login = :login
                """)
                .param("operationId", operationId)
                .param("login", login)
                .query(ROW_MAPPER)
                .optional();
    }

    public List<CashOperation> findPending(int limit) {
        return jdbcClient.sql("""
                SELECT *
                FROM cash.cash_operations
                WHERE status = 'PENDING'
                ORDER BY updated_at, operation_id
                LIMIT :limit
                """)
                .param("limit", limit)
                .query(ROW_MAPPER)
                .list();
    }

    public boolean complete(
            UUID operationId,
            long resultBalance
    ) {
        return jdbcClient.sql("""
                UPDATE cash.cash_operations
                SET status = 'COMPLETED',
                    result_balance = :resultBalance,
                    error_code = NULL,
                    updated_at = CURRENT_TIMESTAMP
                WHERE operation_id = :operationId
                  AND status = 'PENDING'
                """)
                .param("operationId", operationId)
                .param("resultBalance", resultBalance)
                .update() == 1;
    }

    public boolean reject(
            UUID operationId,
            String errorCode
    ) {
        return jdbcClient.sql("""
                UPDATE cash.cash_operations
                SET status = 'REJECTED',
                    result_balance = NULL,
                    error_code = :errorCode,
                    updated_at = CURRENT_TIMESTAMP
                WHERE operation_id = :operationId
                  AND status = 'PENDING'
                """)
                .param("operationId", operationId)
                .param("errorCode", errorCode)
                .update() == 1;
    }

    public void touchPending(UUID operationId) {
        jdbcClient.sql("""
                UPDATE cash.cash_operations
                SET updated_at = CURRENT_TIMESTAMP
                WHERE operation_id = :operationId
                  AND status = 'PENDING'
                """)
                .param("operationId", operationId)
                .update();
    }
}