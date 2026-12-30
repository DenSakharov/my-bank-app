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
import org.springframework.transaction.IllegalTransactionStateException;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.accountsservice.repository.AccountRepository;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class AccountOutboxIntegrationTest {

    private static final String LOGIN = "outbox-test-user";
    private static final LocalDate BIRTHDATE =
            LocalDate.of(1995, 1, 1);

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private OutboxService outboxService;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcClient.sql("""
                DELETE FROM accounts.outbox_events
                WHERE aggregate_id = :login
                """)
                .param("login", LOGIN)
                .update();

        jdbcClient.sql("""
                DELETE FROM accounts.accounts
                WHERE login = :login
                """)
                .param("login", LOGIN)
                .update();
    }

    @Test
    void shouldSaveProfileAndOutboxEvent() {
        var account = accountService.saveProfile(
                LOGIN,
                "Alice",
                BIRTHDATE
        );

        assertThat(account.login()).isEqualTo(LOGIN);
        assertThat(accountRepository.findByLogin(LOGIN))
                .isPresent();

        var event = jdbcClient.sql("""
                SELECT event_type,
                       status,
                       attempts,
                       payload ->> 'login' AS login,
                       payload ->> 'message' AS message
                FROM accounts.outbox_events
                WHERE aggregate_id = :login
                """)
                .param("login", LOGIN)
                .query()
                .singleRow();

        assertThat(event)
                .containsEntry("event_type", "ACCOUNT_PROFILE_UPDATED")
                .containsEntry("status", "PENDING")
                .containsEntry("attempts", 0)
                .containsEntry("login", LOGIN)
                .containsEntry("message", "Account profile updated");
    }

    @Test
    void shouldCreateNewEventWhenProfileIsUpdated() {
        accountService.saveProfile(LOGIN, "Alice", BIRTHDATE);
        accountService.saveProfile(LOGIN, "Alice Smith", BIRTHDATE);

        var account = accountRepository.findByLogin(LOGIN)
                .orElseThrow();

        assertThat(account.name()).isEqualTo("Alice Smith");
        assertThat(countEvents()).isEqualTo(2);
    }

    @Test
    void shouldRollbackProfileCreationWhenOutboxInsertFails() {
        blockOutboxInsert();

        try {
            assertThatThrownBy(() ->
                    accountService.saveProfile(
                            LOGIN,
                            "Alice",
                            BIRTHDATE
                    ))
                    .isInstanceOf(DataIntegrityViolationException.class);

            assertThat(accountRepository.findByLogin(LOGIN))
                    .isEmpty();

            assertThat(countEvents()).isZero();
        } finally {
            unblockOutboxInsert();
        }
    }

    @Test
    void shouldRollbackProfileUpdateWhenOutboxInsertFails() {
        accountService.saveProfile(LOGIN, "Alice", BIRTHDATE);

        blockOutboxInsert();

        try {
            assertThatThrownBy(() ->
                    accountService.saveProfile(
                            LOGIN,
                            "Alice Smith",
                            BIRTHDATE
                    ))
                    .isInstanceOf(DataIntegrityViolationException.class);

            var account = accountRepository.findByLogin(LOGIN)
                    .orElseThrow();

            assertThat(account.name()).isEqualTo("Alice");
            assertThat(countEvents()).isEqualTo(1);
        } finally {
            unblockOutboxInsert();
        }
    }

    @Test
    void shouldRejectPublishingOutsideTransaction() {
        assertThatThrownBy(() ->
                outboxService.publishProfileUpdated(LOGIN))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(countEvents()).isZero();
    }

    private long countEvents() {
        return jdbcClient.sql("""
                SELECT COUNT(*)
                FROM accounts.outbox_events
                WHERE aggregate_id = :login
                """)
                .param("login", LOGIN)
                .query(Long.class)
                .single();
    }

    private void blockOutboxInsert() {
        jdbcClient.sql("""
                ALTER TABLE accounts.outbox_events
                ADD CONSTRAINT test_block_outbox_insert
                CHECK (aggregate_id <> 'outbox-test-user')
                NOT VALID
                """)
                .update();
    }

    private void unblockOutboxInsert() {
        jdbcClient.sql("""
                ALTER TABLE accounts.outbox_events
                DROP CONSTRAINT IF EXISTS test_block_outbox_insert
                """)
                .update();
    }
}