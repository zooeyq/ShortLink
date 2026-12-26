package com.njust.shortlink.cache;

import com.njust.shortlink.mapper.LinkLifecycleMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * 短码布隆过滤器。位图放在 Redis 中；Redis 不可用时 fail-open，由数据库兜底。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "short-link.cache.enabled", havingValue = "true", matchIfMissing = true)
public class LinkBloomFilter {
    private static final DefaultRedisScript<Long> CONTAINS_SCRIPT = new DefaultRedisScript<>(
            "for i = 1, #ARGV do "
                    + "if redis.call('GETBIT', KEYS[1], ARGV[i]) == 0 then return 0 end "
                    + "end return 1", Long.class);
    private static final DefaultRedisScript<Long> ADD_SCRIPT = new DefaultRedisScript<>(
            "for i = 1, #ARGV do redis.call('SETBIT', KEYS[1], ARGV[i], 1) end return 1", Long.class);

    private final StringRedisTemplate redis;
    private final LinkLifecycleMapper lifecycleMapper;
    private final String key;
    private final long bitCount;
    private final int hashCount;
    private volatile boolean available = true;

    public LinkBloomFilter(StringRedisTemplate redis, LinkLifecycleMapper lifecycleMapper,
                           @Value("${short-link.cache.bloom-key:sl:bloom:short-codes:v1}") String key,
                           @Value("${short-link.cache.bloom-bits:8388608}") long bitCount,
                           @Value("${short-link.cache.bloom-hash-count:7}") int hashCount) {
        this.redis = redis;
        this.lifecycleMapper = lifecycleMapper;
        this.key = key;
        this.bitCount = Math.max(bitCount, 64L);
        this.hashCount = Math.max(hashCount, 1);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        if (!available) {
            return;
        }
        try {
            for (String code : lifecycleMapper.selectActiveShortCodes()) {
                add(code);
            }
        } catch (RuntimeException exception) {
            disable(exception);
        }
    }

    public boolean mightContain(String shortCode) {
        if (!available) {
            return true;
        }
        try {
            Long result = redis.execute(CONTAINS_SCRIPT, List.of(key), (Object[]) offsets(shortCode));
            return Long.valueOf(1L).equals(result);
        } catch (RuntimeException exception) {
            disable(exception);
            return true;
        }
    }

    public void add(String shortCode) {
        if (!available || shortCode == null) {
            return;
        }
        try {
            redis.execute(ADD_SCRIPT, List.of(key), (Object[]) offsets(shortCode));
        } catch (RuntimeException exception) {
            disable(exception);
        }
    }

    private void disable(RuntimeException exception) {
        available = false;
        log.warn("Redis Bloom filter unavailable; falling back to database lookups: {}", exception.getMessage());
    }

    private String[] offsets(String shortCode) {
        byte[] digest = digest(shortCode);
        long h1 = toLong(digest, 0);
        long h2 = toLong(digest, 8);
        String[] result = new String[hashCount];
        for (int i = 0; i < hashCount; i++) {
            long position = Math.floorMod(h1 + (long) i * h2, bitCount);
            result[i] = Long.toString(position);
        }
        return result;
    }

    private byte[] digest(String shortCode) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(shortCode.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private long toLong(byte[] bytes, int offset) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (bytes[offset + i] & 0xffL);
        }
        return value;
    }
}
