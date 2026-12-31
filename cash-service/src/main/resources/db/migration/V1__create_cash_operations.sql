CREATE TABLE cash.cash_operations
(
    operation_id UUID PRIMARY KEY,
    login VARCHAR(100) NOT NULL,
    operation_type VARCHAR(20) NOT NULL,
    amount BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    result_balance BIGINT,
    error_code VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_cash_login
        CHECK (BTRIM(login) <> ''),

    CONSTRAINT chk_cash_operation_type
        CHECK (operation_type IN ('DEPOSIT', 'WITHDRAW')),

    CONSTRAINT chk_cash_amount
        CHECK (amount > 0),

    CONSTRAINT chk_cash_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'REJECTED')),

    CONSTRAINT chk_cash_result
        CHECK (
            (status = 'PENDING'
                AND result_balance IS NULL
                AND error_code IS NULL)
                OR
            (status = 'COMPLETED'
                AND result_balance IS NOT NULL
                AND result_balance >= 0
                AND error_code IS NULL)
                OR
            (status = 'REJECTED'
                AND result_balance IS NULL
                AND error_code IS NOT NULL)
            )
);

CREATE INDEX idx_cash_operations_login
    ON cash.cash_operations (login, created_at DESC);

CREATE INDEX idx_cash_operations_pending
    ON cash.cash_operations (created_at)
    WHERE status = 'PENDING';