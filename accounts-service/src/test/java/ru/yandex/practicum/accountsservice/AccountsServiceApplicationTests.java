package ru.yandex.practicum.accountsservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import ru.yandex.practicum.accountsservice.config.PostgresTestConfiguration;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@ActiveProfiles("test")
class AccountsServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}