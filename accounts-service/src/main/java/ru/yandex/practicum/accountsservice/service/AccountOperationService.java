package ru.yandex.practicum.accountsservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.accountsservice.exception.OperationConflictException;
import ru.yandex.practicum.accountsservice.model.*;
import ru.yandex.practicum.accountsservice.repository.AccountOperationRepository;
import ru.yandex.practicum.accountsservice.repository.AccountRepository;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountOperationService {

    private final AccountRepository accountRepository;
    private final AccountOperationRepository operationRepository;

    public AccountOperationService(
            AccountRepository accountRepository,
            AccountOperationRepository operationRepository
    ) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AccountOperation execute(OperationCommand command) {
        validate(command);

        if (!operationRepository.tryCreate(command)) {
            AccountOperation existing = getOperation(
                    command.operationId()
            );

            ensureSameCommand(existing, command);

            return existing;
        }

        switch (command.operationType()) {
            case DEPOSIT -> deposit(command);
            case WITHDRAW -> withdraw(command);
            case TRANSFER -> transfer(command);
        }

        return getOperation(command.operationId());
    }

    private void deposit(OperationCommand command) {
        Optional<Account> account =
                accountRepository.findByLoginForUpdate(
                        command.sourceLogin()
                );

        if (account.isEmpty()) {
            reject(command, "ACCOUNT_NOT_FOUND");
            return;
        }

        long balance = account.get().balance();

        if (balance > Long.MAX_VALUE - command.amount()) {
            reject(command, "BALANCE_OVERFLOW");
            return;
        }

        long newBalance = balance + command.amount();

        accountRepository.updateBalance(
                command.sourceLogin(), newBalance
        );

        operationRepository.complete(
                command.operationId(), newBalance
        );
    }

    private void withdraw(OperationCommand command) {
        Optional<Account> account =
                accountRepository.findByLoginForUpdate(
                        command.sourceLogin()
                );

        if (account.isEmpty()) {
            reject(command, "ACCOUNT_NOT_FOUND");
            return;
        }

        long balance = account.get().balance();

        if (balance < command.amount()) {
            reject(command, "INSUFFICIENT_FUNDS");
            return;
        }

        long newBalance = balance - command.amount();

        accountRepository.updateBalance(
                command.sourceLogin(), newBalance
        );

        operationRepository.complete(
                command.operationId(), newBalance
        );
    }

    private void transfer(OperationCommand command) {
        String sourceLogin = command.sourceLogin();
        String recipientLogin = command.recipientLogin();

        boolean sourceFirst =
                sourceLogin.compareTo(recipientLogin) < 0;

        String firstLogin = sourceFirst
                ? sourceLogin : recipientLogin;

        String secondLogin = sourceFirst
                ? recipientLogin : sourceLogin;

        Optional<Account> first =
                accountRepository.findByLoginForUpdate(firstLogin);

        Optional<Account> second =
                accountRepository.findByLoginForUpdate(secondLogin);

        Optional<Account> source = sourceFirst ? first : second;
        Optional<Account> recipient = sourceFirst ? second : first;

        if (source.isEmpty()) {
            reject(command, "ACCOUNT_NOT_FOUND");
            return;
        }

        if (recipient.isEmpty()) {
            reject(command, "RECIPIENT_NOT_FOUND");
            return;
        }

        long sourceBalance = source.get().balance();
        long recipientBalance = recipient.get().balance();

        if (sourceBalance < command.amount()) {
            reject(command, "INSUFFICIENT_FUNDS");
            return;
        }

        if (recipientBalance > Long.MAX_VALUE - command.amount()) {
            reject(command, "BALANCE_OVERFLOW");
            return;
        }

        long newSourceBalance =
                sourceBalance - command.amount();

        long newRecipientBalance =
                recipientBalance + command.amount();

        accountRepository.updateBalance(
                sourceLogin, newSourceBalance
        );

        accountRepository.updateBalance(
                recipientLogin, newRecipientBalance
        );

        operationRepository.complete(
                command.operationId(), newSourceBalance
        );
    }

    private void reject(
            OperationCommand command,
            String errorCode
    ) {
        operationRepository.reject(
                command.operationId(), errorCode
        );
    }

    private AccountOperation getOperation(UUID operationId) {
        return operationRepository.findById(operationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Operation not found"
                ));
    }

    private void ensureSameCommand(
            AccountOperation existing,
            OperationCommand command
    ) {
        boolean same =
                existing.operationType() == command.operationType()
                        && Objects.equals(
                        existing.sourceLogin(), command.sourceLogin()
                )
                        && Objects.equals(
                        existing.recipientLogin(), command.recipientLogin()
                )
                        && existing.amount() == command.amount();

        if (!same) {
            throw new OperationConflictException(
                    "Operation ID already used with different parameters"
            );
        }
    }

    private void validate(OperationCommand command) {
        if (command == null
                || command.operationId() == null
                || command.operationType() == null) {
            throw new IllegalArgumentException("Invalid operation");
        }

        validateLogin(command.sourceLogin());

        if (command.amount() <= 0) {
            throw new IllegalArgumentException(
                    "Amount must be positive"
            );
        }

        if (command.operationType() == OperationType.TRANSFER) {
            validateLogin(command.recipientLogin());

            if (command.sourceLogin().equals(
                    command.recipientLogin()
            )) {
                throw new IllegalArgumentException(
                        "Cannot transfer to the same account"
                );
            }
        } else if (command.recipientLogin() != null) {
            throw new IllegalArgumentException(
                    "Recipient is only allowed for transfers"
            );
        }
    }

    private void validateLogin(String login) {
        if (login == null || login.isBlank()
                || login.length() > 100) {
            throw new IllegalArgumentException("Invalid login");
        }
    }
}