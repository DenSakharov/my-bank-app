package ru.yandex.practicum.notificationsservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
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
import org.springframework.test.web.servlet.ResultActions;
import ru.yandex.practicum.notificationsservice.config.SecurityConfiguration;
import ru.yandex.practicum.notificationsservice.dto.NotificationRequest;
import ru.yandex.practicum.notificationsservice.exception.NotificationConflictException;
import ru.yandex.practicum.notificationsservice.service.NotificationService;

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(NotificationController.class)
@ActiveProfiles("test")
@Import(SecurityConfiguration.class)
class NotificationControllerTest {

    private static final String URL = "/internal/notifications";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final UUID eventId = UUID.randomUUID();

    private final NotificationRequest validRequest =
            new NotificationRequest(
                    eventId,
                    "alice",
                    "Account profile updated"
            );

    @Test
    void shouldAcceptValidNotification() throws Exception {
        send(validRequest)
                .andExpect(status().isNoContent());

        verify(notificationService).receive(validRequest);
    }

    @Test
    void shouldReturnConflictForDifferentPayload() throws Exception {
        doThrow(new NotificationConflictException(eventId))
                .when(notificationService)
                .receive(validRequest);

        send(validRequest)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldRejectMissingEventId() throws Exception {
        send(new NotificationRequest(
                null,
                "alice",
                "Account profile updated"
        )).andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void shouldRejectInvalidLogin(String login) throws Exception {
        send(new NotificationRequest(
                eventId,
                login,
                "Account profile updated"
        )).andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectTooLongLogin() throws Exception {
        send(new NotificationRequest(
                eventId,
                "a".repeat(101),
                "Account profile updated"
        )).andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void shouldRejectInvalidMessage(String message) throws Exception {
        send(new NotificationRequest(
                eventId,
                "alice",
                message
        )).andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {
        mockMvc.perform(post(URL)
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_INTERNAL_NOTIFY"
                                )
                        ))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectMissingBody() throws Exception {
        mockMvc.perform(post(URL)
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_INTERNAL_NOTIFY"
                                )
                        ))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                validRequest
                        )))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ACCOUNTS",
            "CASH",
            "TRANSFER",
            "INTERNAL_CASH",
            "INTERNAL_TRANSFER"
    })
    void shouldRejectIncorrectRole(String role) throws Exception {
        mockMvc.perform(post(URL)
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + role
                                )
                        ))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                validRequest
                        )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectGetRequest() throws Exception {
        mockMvc.perform(get(URL)
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_INTERNAL_NOTIFY"
                                )
                        )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldRejectUnknownEndpoint() throws Exception {
        mockMvc.perform(get("/internal/unknown")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_INTERNAL_NOTIFY"
                                )
                        )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(notificationService);
    }

    private ResultActions send(NotificationRequest request)
            throws Exception {

        return mockMvc.perform(post(URL)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority(
                                "ROLE_INTERNAL_NOTIFY"
                        )
                ))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}