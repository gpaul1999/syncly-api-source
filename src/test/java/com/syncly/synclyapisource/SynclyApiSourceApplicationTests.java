package com.syncly.synclyapisource;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Integration test — requires Docker Compose stack (PostgreSQL, Redis, RabbitMQ)")
class SynclyApiSourceApplicationTests {

    @Test
    void contextLoads() {
    }

}
