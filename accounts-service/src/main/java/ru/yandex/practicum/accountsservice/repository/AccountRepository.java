package ru.yandex.practicum.accountsservice.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.accountsservice.model.Account;
import ru.yandex.practicum.accountsservice.model.AccountRecipient;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class AccountRepository {

    private static final RowMapper<Account> ACCOUNT_ROW_MAPPER =
            (rs, rowNum) -> new Account(
                    rs.getString("login"),
                    rs.getString("name"),
                    rs.getObject("birthdate", LocalDate.class),
                    rs.getLong("balance"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                    rs.getObject("updated_at", OffsetDateTime.class).toInstant()
            );

    private final JdbcClient jdbcClient;

    public AccountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<Account> findByLogin(String login) {
        return jdbcClient.sql("""
                SELECT login, name, birthdate, balance,
                       created_at, updated_at
                FROM accounts.accounts
                WHERE login = :login
                """)
                .param("login", login)
                .query(ACCOUNT_ROW_MAPPER)
                .optional();
    }

    public List<AccountRecipient> findRecipients(String login) {
        return jdbcClient.sql("""
            SELECT login, name
            FROM accounts.accounts
            WHERE login <> :login
            ORDER BY name, login
            """)
                .param("login", login)
                .query(AccountRecipient.class)
                .list();
    }

    public Account saveProfile(
            String login,
            String name,
            LocalDate birthdate
    ) {
        return jdbcClient.sql("""
                INSERT INTO accounts.accounts (
                    login, name, birthdate
                )
                VALUES (
                    :login, :name, :birthdate
                )
                ON CONFLICT (login)
                DO UPDATE SET
                    name = EXCLUDED.name,
                    birthdate = EXCLUDED.birthdate,
                    updated_at = CURRENT_TIMESTAMP
                RETURNING login, name, birthdate, balance,
                          created_at, updated_at
                """)
                .param("login", login)
                .param("name", name)
                .param("birthdate", birthdate)
                .query(ACCOUNT_ROW_MAPPER)
                .single();
    }

    public Optional<Account> findByLoginForUpdate(String login) {
        return jdbcClient.sql("""
            SELECT login, name, birthdate, balance,
                   created_at, updated_at
            FROM accounts.accounts
            WHERE login = :login
            FOR UPDATE
            """)
                .param("login", login)
                .query(ACCOUNT_ROW_MAPPER)
                .optional();
    }

    public void updateBalance(String login, long balance) {
        int affectedRows = jdbcClient.sql("""
            UPDATE accounts.accounts
            SET balance = :balance,
                updated_at = CURRENT_TIMESTAMP
            WHERE login = :login
            """)
                .param("login", login)
                .param("balance", balance)
                .update();

        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Account balance update failed"
            );
        }
    }
}