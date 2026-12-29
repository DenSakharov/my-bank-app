package ru.yandex.practicum.accountsservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class AccountsServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}