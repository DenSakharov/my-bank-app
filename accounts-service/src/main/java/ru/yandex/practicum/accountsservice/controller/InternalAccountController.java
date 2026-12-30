package ru.yandex.practicum.accountsservice.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import ru.yandex.practicum.accountsservice.dto.CashOperationRequest;
import ru.yandex.practicum.accountsservice.dto.TransferOperationRequest;
import ru.yandex.practicum.accountsservice.dto.OperationResponse;
import ru.yandex.practicum.accountsservice.model.OperationCommand;
import ru.yandex.practicum.accountsservice.model.OperationType;
import ru.yandex.practicum.accountsservice.service.AccountOperationService;

@RestController
@RequestMapping("/internal/accounts")
public class InternalAccountController {

    private final AccountOperationService operationService;

    public InternalAccountController(
            AccountOperationService operationService
    ) {
        this.operationService = operationService;
    }

    @PostMapping("/cash")
    public OperationResponse executeCashOperation(
            @Valid @RequestBody CashOperationRequest request
    ) {
        if (request.operationType() != OperationType.DEPOSIT
                && request.operationType() != OperationType.WITHDRAW) {
            throw new IllegalArgumentException(
                    "Unsupported cash operation type"
            );
        }

        OperationCommand command = new OperationCommand(
                request.operationId(),
                request.operationType(),
                request.login(),
                null,
                request.amount()
        );

        return OperationResponse.from(
                operationService.execute(command)
        );
    }

    @PostMapping("/transfer")
    public OperationResponse executeTransfer(
            @Valid @RequestBody TransferOperationRequest request
    ) {
        OperationCommand command = new OperationCommand(
                request.operationId(),
                OperationType.TRANSFER,
                request.sourceLogin(),
                request.recipientLogin(),
                request.amount()
        );

        return OperationResponse.from(
                operationService.execute(command)
        );
    }
}