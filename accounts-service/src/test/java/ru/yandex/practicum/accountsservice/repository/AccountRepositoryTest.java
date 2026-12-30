package ru.yandex.practicum.accountsservice.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;
import ru.yandex.practicum.accountsservice.model.Account;
import ru.yandex.practicum.accountsservice.model.AccountRecipient;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
@ActiveProfiles("test")
class AccountRepositoryTest {

    private static final LocalDate BIRTHDATE =
            LocalDate.of(1995, 5, 12);

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void shouldCreateAccountWithZeroBalance() {
        Account account = accountRepository.saveProfile(
                "alice", "Alice Smith", BIRTHDATE
        );

        assertThat(account.login()).isEqualTo("alice");
        assertThat(account.name()).isEqualTo("Alice Smith");
        assertThat(account.birthdate()).isEqualTo(BIRTHDATE);
        assertThat(account.balance()).isZero();
        assertThat(account.createdAt()).isNotNull();
        assertThat(account.updatedAt()).isNotNull();

        assertThat(accountRepository.findByLogin("alice"))
                .contains(account);
    }

    @Test
    void shouldReturnEmptyWhenAccountDoesNotExist() {
        assertThat(accountRepository.findByLogin("unknown"))
                .isEmpty();
    }

    @Test
    void shouldUpdateProfileWithoutChangingBalance() {
        Account original = accountRepository.saveProfile(
                "alice", "Alice", BIRTHDATE
        );

        jdbcClient.sql("""
                UPDATE accounts.accounts
                SET balance = 5000
                WHERE login = :login
                """)
                .param("login", "alice")
                .update();

        LocalDate newBirthdate = LocalDate.of(1995, 6, 15);

        Account updated = accountRepository.saveProfile(
                "alice", "Alice Smith", newBirthdate
        );

        assertThat(updated.name()).isEqualTo("Alice Smith");
        assertThat(updated.birthdate()).isEqualTo(newBirthdate);
        assertThat(updated.balance()).isEqualTo(5000);
        assertThat(updated.createdAt())
                .isEqualTo(original.createdAt());

        assertThat(accountRepository.findByLogin("alice"))
                .contains(updated);

        Long count = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM accounts.accounts
                WHERE login = :login
                """)
                .param("login", "alice")
                .query(Long.class)
                .single();

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void shouldReturnOtherAccountsOrderedByName() {
        accountRepository.saveProfile("alice", "Alice", BIRTHDATE);
        accountRepository.saveProfile("charlie", "Charlie", BIRTHDATE);
        accountRepository.saveProfile("bob", "Bob", BIRTHDATE);

        assertThat(accountRepository.findRecipients("alice"))
                .extracting(AccountRecipient::login)
                .containsExactly("bob", "charlie");
    }
}