package ru.yandex.practicum.accountsservice.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ru.yandex.practicum.accountsservice.config.SecurityConfiguration;
import ru.yandex.practicum.accountsservice.model.Account;
import ru.yandex.practicum.accountsservice.model.AccountRecipient;
import ru.yandex.practicum.accountsservice.service.AccountService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request
        .SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final LocalDate BIRTHDATE =
            LocalDate.of(1995, 1, 1);

    private static final Instant NOW =
            Instant.parse("2026-12-30T12:00:00Z");

    @Test
    void shouldReturnOwnProfile() throws Exception {
        when(accountService.findByLogin("alice"))
                .thenReturn(Optional.of(
                        new Account(
                                "alice", "Alice",
                                BIRTHDATE, 1000,
                                NOW, NOW
                        )
                ));

        mockMvc.perform(get("/api/accounts/me")
                        .with(jwt()
                                .jwt(token -> token.subject("alice"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCOUNTS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("alice"))
                .andExpect(jsonPath("$.balance").value(1000))
                .andExpect(jsonPath("$.createdAt").doesNotExist());

        verify(accountService).findByLogin("alice");
    }

    @Test
    void shouldReturn404WhenProfileDoesNotExist()
            throws Exception {

        when(accountService.findByLogin("alice"))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/accounts/me")
                        .with(jwt()
                                .jwt(token -> token.subject("alice"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCOUNTS"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldUpdateOwnProfile() throws Exception {
        when(accountService.saveProfile(
                "alice", "Alice", BIRTHDATE
        )).thenReturn(new Account(
                "alice", "Alice", BIRTHDATE,
                1000, NOW, NOW
        ));

        mockMvc.perform(put("/api/accounts/me")
                        .with(jwt()
                                .jwt(token -> token.subject("alice"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCOUNTS")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Alice",
                                    "birthdate": "1995-01-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("alice"))
                .andExpect(jsonPath("$.name").value("Alice"));

        verify(accountService).saveProfile(
                "alice", "Alice", BIRTHDATE
        );
    }

    @Test
    void shouldRejectInvalidProfile() throws Exception {
        mockMvc.perform(put("/api/accounts/me")
                        .with(jwt()
                                .jwt(token -> token.subject("alice"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCOUNTS")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "",
                                    "birthdate": "1995-01-01"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldReturnRecipients() throws Exception {
        when(accountService.findRecipients("alice"))
                .thenReturn(List.of(
                        new AccountRecipient("bob", "Bob")
                ));

        mockMvc.perform(get("/api/accounts/recipients")
                        .with(jwt()
                                .jwt(token -> token.subject("alice"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCOUNTS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].login").value("bob"))
                .andExpect(jsonPath("$[0].name").value("Bob"))
                .andExpect(jsonPath("$[0].balance").doesNotExist())
                .andExpect(jsonPath("$[0].birthdate").doesNotExist());
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/accounts/me"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRejectServiceWithoutRequiredRole()
            throws Exception {

        mockMvc.perform(get("/api/accounts/me")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_INTERNAL_CASH"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"name": "   ", "birthdate": "1995-01-01"}
            """,
            """
            {"name": null, "birthdate": "1995-01-01"}
            """,
            """
            {"birthdate": "1995-01-01"}
            """,
            """
            {"name": "Alice"}
            """,
            """
            {"name": "Alice", "birthdate": null}
            """,
            """
            {"name": "Alice", "birthdate": "invalid"}
            """,
            """
            {"name": "Alice", "birthdate": "1995-02-30"}
            """,
            "{invalid json"
    })
    void shouldRejectInvalidRequest(String request)
            throws Exception {

        mockMvc.perform(put("/api/accounts/me")
                        .with(authenticatedUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRejectTooLongName() throws Exception {
        String request = """
            {
                "name": "%s",
                "birthdate": "1995-01-01"
            }
            """.formatted("a".repeat(201));

        mockMvc.perform(put("/api/accounts/me")
                        .with(authenticatedUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldReturnProblemDetailForUnderageUser()
            throws Exception {

        LocalDate birthdate = LocalDate.of(2008, 12, 30);

        when(accountService.saveProfile(
                "alice", "Alice", birthdate
        )).thenThrow(new IllegalArgumentException(
                "Account holder must be older than 18"
        ));

        mockMvc.perform(put("/api/accounts/me")
                        .with(authenticatedUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "name": "Alice",
                                "birthdate": "2008-12-30"
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value(
                        "Account holder must be older than 18"
                ));
    }

    @Test
    void shouldIgnoreClientSuppliedLoginAndBalance()
            throws Exception {

        when(accountService.saveProfile(
                "alice", "Alice", BIRTHDATE
        )).thenReturn(new Account(
                "alice", "Alice", BIRTHDATE,
                1000, NOW, NOW
        ));

        mockMvc.perform(put("/api/accounts/me")
                        .with(authenticatedUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "login": "bob",
                                "name": "Alice",
                                "birthdate": "1995-01-01",
                                "balance": 999999999
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("alice"))
                .andExpect(jsonPath("$.balance").value(1000));

        verify(accountService).saveProfile(
                "alice", "Alice", BIRTHDATE
        );

        verifyNoMoreInteractions(accountService);
    }

    @Test
    void shouldReturnEmptyRecipientsList() throws Exception {
        when(accountService.findRecipients("alice"))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/accounts/recipients")
                        .with(authenticatedUser()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void shouldRejectUnauthenticatedProfileUpdate()
            throws Exception {

        mockMvc.perform(put("/api/accounts/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "name": "Alice",
                                "birthdate": "1995-01-01"
                            }
                            """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRejectUnauthorizedRecipientsAccess()
            throws Exception {

        mockMvc.perform(get("/api/accounts/recipients")
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(
                                                "ROLE_INTERNAL_CASH"
                                        )
                                )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountService);
    }

    private static RequestPostProcessor authenticatedUser() {
        return jwt()
                .jwt(token -> token.subject("alice"))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_ACCOUNTS")
                );
    }
}