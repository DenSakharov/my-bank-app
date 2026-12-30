package ru.yandex.practicum.accountsservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.yandex.practicum.accountsservice.model.Account;
import ru.yandex.practicum.accountsservice.repository.AccountRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-12-30T12:00:00Z");

    @Mock
    private AccountRepository accountRepository;

    private AccountService accountService;

    @Mock
    private OutboxService outboxService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        accountService = new AccountService(
                accountRepository,
                clock,
                outboxService
        );
    }

    @Test
    void shouldSaveValidProfile() {
        LocalDate birthdate = LocalDate.of(2008, 12, 29);

        Account expected = new Account(
                "alice",
                "Alice",
                birthdate,
                0L,
                NOW,
                NOW
        );

        when(accountRepository.saveProfile(
                "alice", "Alice", birthdate
        )).thenReturn(expected);

        Account actual = accountService.saveProfile(
                "alice", "  Alice  ", birthdate
        );

        assertThat(actual).isEqualTo(expected);

        verify(accountRepository).saveProfile(
                "alice", "Alice", birthdate
        );

        verify(outboxService).publishProfileUpdated("alice");
    }

    @Test
    void shouldRejectExactly18YearsOld() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "alice",
                        "Alice",
                        LocalDate.of(2008, 12, 30)
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }

    @Test
    void shouldRejectUnderageUser() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "alice",
                        "Alice",
                        LocalDate.of(2010, 1, 1)
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }

    @Test
    void shouldRejectBlankName() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "alice",
                        "   ",
                        LocalDate.of(1995, 1, 1)
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }

    @Test
    void shouldRejectMissingBirthdate() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "alice", "Alice", null
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }

    @Test
    void shouldRejectTooLongName() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "alice",
                        "a".repeat(201),
                        LocalDate.of(1995, 1, 1)
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }

    @Test
    void shouldRejectBlankLogin() {
        assertThatThrownBy(() ->
                accountService.saveProfile(
                        "",
                        "Alice",
                        LocalDate.of(1995, 1, 1)
                ))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository);

        verifyNoInteractions(accountRepository, outboxService);
    }
}