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
import ru.yandex.practicum.accountsservice.exception.OperationConflictException;
import ru.yandex.practicum.accountsservice.model.AccountOperation;
import ru.yandex.practicum.accountsservice.model.OperationCommand;
import ru.yandex.practicum.accountsservice.model.OperationStatus;
import ru.yandex.practicum.accountsservice.model.OperationType;
import ru.yandex.practicum.accountsservice.service.AccountOperationService;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request
        .SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.*;

@WebMvcTest(InternalAccountController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class InternalAccountControllerTest {

    private static final String CASH_URL =
            "/internal/accounts/cash";

    private static final String TRANSFER_URL =
            "/internal/accounts/transfer";

    private static final UUID OPERATION_ID =
            UUID.fromString(
                    "e77e09c2-5031-4e13-a6f1-2945ddcaad77"
            );

    private static final Instant NOW =
            Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountOperationService operationService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static RequestPostProcessor authenticatedAs(
            String role
    ) {
        return jwt().authorities(
                new SimpleGrantedAuthority("ROLE_" + role)
        );
    }

    private static String cashRequest(
            String operationType,
            long amount
    ) {
        return """
                {
                    "operationId": "%s",
                    "login": "alice",
                    "operationType": "%s",
                    "amount": %d
                }
                """.formatted(
                OPERATION_ID, operationType, amount
        );
    }

    private static String transferRequest(
            String recipient,
            long amount
    ) {
        return """
                {
                    "operationId": "%s",
                    "sourceLogin": "alice",
                    "recipientLogin": "%s",
                    "amount": %d
                }
                """.formatted(
                OPERATION_ID, recipient, amount
        );
    }

    private static AccountOperation result(
            OperationCommand command,
            OperationStatus status,
            Long balance,
            String errorCode
    ) {
        return new AccountOperation(
                command.operationId(),
                command.operationType(),
                command.sourceLogin(),
                command.recipientLogin(),
                command.amount(),
                status,
                balance,
                errorCode,
                NOW
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEPOSIT", "WITHDRAW"})
    void shouldExecuteCashOperation(String type)
            throws Exception {

        OperationType operationType =
                OperationType.valueOf(type);

        OperationCommand command = new OperationCommand(
                OPERATION_ID,
                operationType,
                "alice",
                null,
                300
        );

        long balance = operationType == OperationType.DEPOSIT
                ? 1300 : 700;

        when(operationService.execute(command))
                .thenReturn(result(
                        command,
                        OperationStatus.COMPLETED,
                        balance,
                        null
                ));

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest(type, 300)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationId")
                        .value(OPERATION_ID.toString()))
                .andExpect(jsonPath("$.status")
                        .value("COMPLETED"))
                .andExpect(jsonPath("$.resultBalance")
                        .value(balance));

        verify(operationService).execute(command);
    }

    @Test
    void shouldExecuteTransfer() throws Exception {

        OperationCommand command = new OperationCommand(
                OPERATION_ID,
                OperationType.TRANSFER,
                "alice",
                "bob",
                400
        );

        when(operationService.execute(command))
                .thenReturn(result(
                        command,
                        OperationStatus.COMPLETED,
                        600L,
                        null
                ));

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs("INTERNAL_TRANSFER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("bob", 400)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationId")
                        .value(OPERATION_ID.toString()))
                .andExpect(jsonPath("$.status")
                        .value("COMPLETED"))
                .andExpect(jsonPath("$.resultBalance")
                        .value(600));

        verify(operationService).execute(command);
    }

    @Test
    void shouldReturnRejectedCashOperation()
            throws Exception {

        OperationCommand command = new OperationCommand(
                OPERATION_ID,
                OperationType.WITHDRAW,
                "alice",
                null,
                1500
        );

        when(operationService.execute(command))
                .thenReturn(result(
                        command,
                        OperationStatus.REJECTED,
                        null,
                        "INSUFFICIENT_FUNDS"
                ));

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest("WITHDRAW", 1500)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("REJECTED"))
                .andExpect(jsonPath("$.resultBalance")
                        .isEmpty())
                .andExpect(jsonPath("$.errorCode")
                        .value("INSUFFICIENT_FUNDS"));

        verify(operationService).execute(command);
    }

    @Test
    void shouldReturnRejectedTransfer()
            throws Exception {

        OperationCommand command = new OperationCommand(
                OPERATION_ID,
                OperationType.TRANSFER,
                "alice",
                "bob",
                400
        );

        when(operationService.execute(command))
                .thenReturn(result(
                        command,
                        OperationStatus.REJECTED,
                        null,
                        "RECIPIENT_NOT_FOUND"
                ));

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs("INTERNAL_TRANSFER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("bob", 400)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("REJECTED"))
                .andExpect(jsonPath("$.errorCode")
                        .value("RECIPIENT_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void shouldRejectInvalidCashAmount(long amount)
            throws Exception {

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest("DEPOSIT", amount)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(operationService);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void shouldRejectInvalidTransferAmount(long amount)
            throws Exception {

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs("INTERNAL_TRANSFER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("bob", amount)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(operationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRANSFER", "UNKNOWN"})
    void shouldRejectUnsupportedCashOperation(String type)
            throws Exception {

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest(type, 100)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(operationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            """
            {"operationId": "invalid",
             "login": "alice",
             "operationType": "DEPOSIT",
             "amount": 100}
            """,
            """
            {"login": "alice",
             "operationType": "DEPOSIT",
             "amount": 100}
            """,
            """
            {"operationId": "e77e09c2-5031-4e13-a6f1-2945ddcaad77",
             "login": " ",
             "operationType": "DEPOSIT",
             "amount": 100}
            """,
            """
            {"operationId": "e77e09c2-5031-4e13-a6f1-2945ddcaad77",
             "login": "alice",
             "amount": 100}
            """,
            "{invalid json"
    })
    void shouldRejectInvalidCashRequest(String request)
            throws Exception {

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(operationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void shouldRejectBlankRecipient(String recipient)
            throws Exception {

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs("INTERNAL_TRANSFER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest(recipient, 100)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(operationService);
    }

    @Test
    void shouldRejectTransferToSameAccount()
            throws Exception {

        OperationCommand command = new OperationCommand(
                OPERATION_ID,
                OperationType.TRANSFER,
                "alice",
                "alice",
                100
        );

        when(operationService.execute(command))
                .thenThrow(new IllegalArgumentException(
                        "Cannot transfer to the same account"
                ));

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs("INTERNAL_TRANSFER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("alice", 100)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(operationService).execute(command);
    }

    @Test
    void shouldReturnConflictForReusedOperationId()
            throws Exception {

        when(operationService.execute(any(OperationCommand.class)))
                .thenThrow(new OperationConflictException(
                        "Operation ID already used with different parameters"
                ));

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs("INTERNAL_CASH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest("DEPOSIT", 100)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "Operation ID already used with different parameters"
                ));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ACCOUNTS",
            "CASH",
            "TRANSFER",
            "INTERNAL_TRANSFER",
            "INTERNAL_NOTIFY"
    })
    void shouldRejectUnauthorizedCashAccess(String role)
            throws Exception {

        mockMvc.perform(post(CASH_URL)
                        .with(authenticatedAs(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest("DEPOSIT", 100)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(operationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ACCOUNTS",
            "CASH",
            "TRANSFER",
            "INTERNAL_CASH",
            "INTERNAL_NOTIFY"
    })
    void shouldRejectUnauthorizedTransferAccess(String role)
            throws Exception {

        mockMvc.perform(post(TRANSFER_URL)
                        .with(authenticatedAs(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("bob", 100)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(operationService);
    }

    @Test
    void shouldRejectUnauthenticatedCashRequest()
            throws Exception {

        mockMvc.perform(post(CASH_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cashRequest("DEPOSIT", 100)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(operationService);
    }

    @Test
    void shouldRejectUnauthenticatedTransferRequest()
            throws Exception {

        mockMvc.perform(post(TRANSFER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferRequest("bob", 100)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(operationService);
    }
}