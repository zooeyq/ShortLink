package com.njust.shortlink.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis 固定窗口计数限流；Redis 异常后在当前进程内降级为本地计数。
 */
@Slf4j
@Service
public class RateLimitService {
    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCRBY', KEYS[1], ARGV[1]) "
                    + "if tonumber(c) == tonumber(ARGV[1]) then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end "
                    + "return c", Long.class);

    private final StringRedisTemplate redis;
    private final boolean enabled;
    private final long windowMs;
    private final int redirectLimit;
    private final int createLimit;
    private final int batchLimit;
    private final ConcurrentMap<String, LocalWindow> localCounters = new ConcurrentHashMap<>();
    private volatile boolean redisEnabled = true;

    public RateLimitService(StringRedisTemplate redis,
                            @Value("${short-link.rate-limit.enabled:true}") boolean enabled,
                            @Value("${short-link.rate-limit.window-seconds:60}") long windowSeconds,
                            @Value("${short-link.rate-limit.redirect-limit:3000}") int redirectLimit,
                            @Value("${short-link.rate-limit.create-limit:120}") int createLimit,
                            @Value("${short-link.rate-limit.batch-limit:100}") int batchLimit) {
        this.redis = redis;
        this.enabled = enabled;
        this.windowMs = Math.max(windowSeconds, 1L) * 1000L;
        this.redirectLimit = redirectLimit;
        this.createLimit = createLimit;
        this.batchLimit = batchLimit;
    }

    public void checkRedirect(String clientIp) {
        require("redirect:" + (clientIp == null ? "unknown" : clientIp), 1, redirectLimit);
    }

    public void checkCreate(Long userId) {
        require("create:" + userId, 1, createLimit);
    }

    public void checkBatch(Long userId, int cost) {
        require("batch:" + userId, Math.max(cost, 1), batchLimit);
    }

    /**
     * @return true 表示本次请求未超过窗口阈值。
     */
    public boolean tryAcquire(String bucket, int cost, int limit) {
        if (!enabled || limit <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        if (redisEnabled) {
            try {
                long epoch = now / windowMs;
                String key = "sl:rate:" + bucket + ":" + epoch;
                Long result = redis.execute(INCREMENT_SCRIPT, List.of(key),
                        Integer.toString(cost), Long.toString(windowMs + 1000));
                if (result != null) {
                    return result <= limit;
                }
            } catch (RuntimeException exception) {
                redisEnabled = false;
                log.warn("Redis rate limiter unavailable; using local counters until restart: {}", exception.getMessage());
            }
        }
        long epoch = now / windowMs;
        LocalWindow window = localCounters.computeIfAbsent(bucket, key -> new LocalWindow(epoch));
        long count;
        synchronized (window) {
            if (window.epoch != epoch) {
                window.epoch = epoch;
                window.count.set(0);
            }
            count = window.count.addAndGet(cost);
        }
        if (localCounters.size() > 10000) {
            localCounters.entrySet().removeIf(entry -> entry.getValue().epoch < epoch - 1);
        }
        return count <= limit;
    }

    private void require(String bucket, int cost, int limit) {
        if (!tryAcquire(bucket, cost, limit)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "操作太频繁，请稍后再试");
        }
    }

    private static final class LocalWindow {
        private long epoch;
        private final AtomicLong count = new AtomicLong();

        private LocalWindow(long epoch) {
            this.epoch = epoch;
        }
    }
}
