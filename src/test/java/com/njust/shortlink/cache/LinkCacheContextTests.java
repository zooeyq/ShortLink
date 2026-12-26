package com.njust.shortlink.cache;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证缓存开启时构造器注入与 Duration 配置绑定正常（不需要实际连接 Redis）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cachecontext;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql",
        "short-link.cache.enabled=true",
        "short-link.cache.redis-ttl=15m",
        "short-link.cache.redis-ttl-jitter=2m",
        "short-link.cache.local-ttl=45s",
        "short-link.cache.recovery-interval=2s",
        "short-link.click-buffer.enabled=false",
        "short-link.rate-limit.enabled=false"
})
class LinkCacheContextTests {

    @Autowired
    private LinkCacheService linkCacheService;

    @Autowired
    private LinkCacheStore cacheStore;

    @Test
    void cacheBeansLoadWithConfiguredBindings() {
        assertNotNull(linkCacheService);
        assertTrue(cacheStore instanceof RedisLinkCacheStore);
    }
}
