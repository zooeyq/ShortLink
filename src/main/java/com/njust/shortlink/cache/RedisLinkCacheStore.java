package com.njust.shortlink.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Redis 短码缓存存储。每次写入都带基础 TTL 和随机抖动，避免大量键同时失效；
 * 清理使用渐进式 SCAN，不执行阻塞 Redis 的 KEYS。
 */
@Component
@ConditionalOnProperty(name = "short-link.cache.enabled", havingValue = "true", matchIfMissing = true)
public class RedisLinkCacheStore implements LinkCacheStore {
    private static final int SCAN_COUNT = 500;

    private final StringRedisTemplate redis;
    private final String prefix;
    private final long ttlMillis;
    private final long jitterMillis;

    public RedisLinkCacheStore(StringRedisTemplate redis,
                               @Value("${short-link.cache.prefix:sl:link:}") String prefix,
                               @Value("${short-link.cache.redis-ttl:30m}") Duration redisTtl,
                               @Value("${short-link.cache.redis-ttl-jitter:5m}") Duration redisTtlJitter) {
        if (redisTtl == null || redisTtl.isZero() || redisTtl.isNegative()) {
            throw new IllegalArgumentException("short-link.cache.redis-ttl must be positive");
        }
        this.redis = redis;
        this.prefix = prefix;
        this.ttlMillis = redisTtl.toMillis();
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("short-link.cache.redis-ttl must be at least 1 ms");
        }
        long configuredJitter = redisTtlJitter == null ? 0L : Math.max(0L, redisTtlJitter.toMillis());
        // 抖动不放大内存占用到不可预期的范围：最终 TTL 落在 [redisTtl, 2 * redisTtl]。
        this.jitterMillis = Math.min(configuredJitter, this.ttlMillis);
    }

    @Override
    public String get(String shortCode) {
        return redis.opsForValue().get(cacheKey(shortCode));
    }

    @Override
    public void put(String shortCode, String encodedValue) {
        long randomizedTtl = ttlMillis;
        if (jitterMillis > 0) {
            randomizedTtl += ThreadLocalRandom.current().nextLong(jitterMillis + 1);
        }
        redis.opsForValue().set(cacheKey(shortCode), encodedValue, Duration.ofMillis(randomizedTtl));
    }

    @Override
    public void delete(String shortCode) {
        redis.delete(cacheKey(shortCode));
    }

    @Override
    public void purgeAll() {
        ScanOptions options = ScanOptions.scanOptions()
                .match(prefix + "*")
                .count(SCAN_COUNT)
                .build();
        List<String> batch = new ArrayList<>(SCAN_COUNT);
        try (Cursor<String> cursor = redis.scan(options)) {
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= SCAN_COUNT) {
                    redis.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                redis.delete(batch);
            }
        }
    }

    private String cacheKey(String shortCode) {
        return prefix + shortCode;
    }
}
