package ru.yandex.practicum.accountsservice.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.yandex.practicum.accountsservice.dto.AccountResponse;
import ru.yandex.practicum.accountsservice.dto.UpdateProfileRequest;
import ru.yandex.practicum.accountsservice.model.AccountRecipient;
import ru.yandex.practicum.accountsservice.service.AccountService;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/me")
    public ResponseEntity<AccountResponse> getProfile(
            Principal principal
    ) {
        return accountService.findByLogin(principal.getName())
                .map(AccountResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build());
    }

    @PutMapping("/me")
    public AccountResponse updateProfile(
            Principal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return AccountResponse.from(
                accountService.saveProfile(
                        principal.getName(),
                        request.name(),
                        request.birthdate()
                )
        );
    }

    @GetMapping("/recipients")
    public List<AccountRecipient> getRecipients(
            Principal principal
    ) {
        return accountService.findRecipients(
                principal.getName()
        );
    }
}