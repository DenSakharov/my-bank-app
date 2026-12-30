CREATE TABLE accounts.account_operations
(
    operation_id     UUID PRIMARY KEY,
    operation_type   VARCHAR(20) NOT NULL,
    source_login     VARCHAR(100) NOT NULL,
    recipient_login  VARCHAR(100),
    amount           BIGINT NOT NULL,
    status           VARCHAR(20) NOT NULL,
    result_balance   BIGINT,
    error_code       VARCHAR(50),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_operation_type
        CHECK (operation_type IN (
                                  'DEPOSIT', 'WITHDRAW', 'TRANSFER'
            )),

    CONSTRAINT chk_operation_amount
        CHECK (amount > 0),

    CONSTRAINT chk_operation_status
        CHECK (status IN (
                          'PENDING', 'COMPLETED', 'REJECTED'
            )),

    CONSTRAINT chk_operation_recipient
        CHECK (
            (operation_type = 'TRANSFER'
                AND recipient_login IS NOT NULL
                AND recipient_login <> source_login)
                OR
            (operation_type IN ('DEPOSIT', 'WITHDRAW')
                AND recipient_login IS NULL)
            )
);