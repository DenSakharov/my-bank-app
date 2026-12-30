package ru.yandex.practicum.accountsservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.accountsservice.model.Account;
import ru.yandex.practicum.accountsservice.model.AccountRecipient;
import ru.yandex.practicum.accountsservice.repository.AccountRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final Clock clock;
    private final OutboxService outboxService;

    public AccountService(
            AccountRepository accountRepository,
            Clock clock,
            OutboxService outboxService
    ) {
        this.accountRepository = accountRepository;
        this.clock = clock;
        this.outboxService = outboxService;
    }

    public Optional<Account> findByLogin(String login) {
        return accountRepository.findByLogin(login);
    }

    public List<AccountRecipient> findRecipients(String login) {
        return accountRepository.findRecipients(login);
    }

    @Transactional
    public Account saveProfile(
            String login,
            String name,
            LocalDate birthdate
    ) {
        if (login == null || login.isBlank() || login.length() > 100) {
            throw new IllegalArgumentException("Invalid login");
        }

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }

        String normalizedName = name.strip();

        if (normalizedName.length() > 200) {
            throw new IllegalArgumentException("Name is too long");
        }

        if (birthdate == null ||
                !birthdate.isBefore(LocalDate.now(clock).minusYears(18))) {
            throw new IllegalArgumentException(
                    "Account holder must be older than 18"
            );
        }

        Account account = accountRepository.saveProfile(
                login,
                normalizedName,
                birthdate
        );

        outboxService.publishProfileUpdated(account.login());

        return account;
    }
}