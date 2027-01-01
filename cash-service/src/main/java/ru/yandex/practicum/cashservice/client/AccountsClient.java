package ru.yandex.practicum.cashservice.client;

import ru.yandex.practicum.cashservice.dto.AccountsCashRequest;
import ru.yandex.practicum.cashservice.dto.AccountsOperationResponse;

public interface AccountsClient {

    AccountsOperationResponse execute(AccountsCashRequest request);
}