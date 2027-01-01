package ru.yandex.practicum.cashservice.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import ru.yandex.practicum.cashservice.repository.CashOperationRepository;
import ru.yandex.practicum.cashservice.service.CashOperationRecoveryWorker;
import ru.yandex.practicum.cashservice.service.CashOperationService;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "app.recovery",
        name = "enabled",
        havingValue = "true"
)
public class CashOperationRecoveryConfiguration {

    @Bean
    public CashOperationRecoveryWorker cashOperationRecoveryWorker(
            CashOperationRepository repository,
            CashOperationService operationService
    ) {
        return new CashOperationRecoveryWorker(
                repository,
                operationService
        );
    }
}