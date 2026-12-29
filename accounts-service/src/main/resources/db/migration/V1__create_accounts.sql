CREATE TABLE accounts.accounts
(
    login      VARCHAR(100) PRIMARY KEY,
    name       VARCHAR(200) NOT NULL,
    birthdate  DATE NOT NULL,
    balance    BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_accounts_login_not_blank
        CHECK (length(trim(login)) > 0),

    CONSTRAINT chk_accounts_name_not_blank
        CHECK (length(trim(name)) > 0),

    CONSTRAINT chk_accounts_balance_non_negative
        CHECK (balance >= 0)
);