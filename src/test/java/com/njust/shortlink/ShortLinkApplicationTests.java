package com.njust.shortlink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:context;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql",
        "short-link.cache.enabled=false",
        "short-link.click-buffer.enabled=false",
        "short-link.rate-limit.enabled=false"
})
class ShortLinkApplicationTests {

    @Test
    void contextLoads() {
    }

}
