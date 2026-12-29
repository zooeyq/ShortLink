package com.njust.shortlink.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/**
 * 重定向热链接缓存。Redis 正常时只读写共享缓存，不在本地积累副本。
 * Redis 异常时降级到有容量上限、带过期时间的进程内缓存；冷却后仅允许一个线程探测恢复，
 * 探测时先用 SCAN 清理可能过期的共享缓存并丢弃本地副本，再恢复使用 Redis。
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "short-link.cache.enabled", havingValue = "true", matchIfMissing = true)
public class LinkCacheService {
    private final LinkCacheStore cacheStore;
    private final LinkMapper linkMapper;
    private final LinkBloomFilter bloomFilter;
    private final Cache<String, ShortLink> localCache;
    private final LongSupplier nanoTime;
    private final long recoveryIntervalNanos;
    private final AtomicBoolean recovering = new AtomicBoolean(false);
    private volatile boolean redisEnabled = true;
    private volatile long nextRecoveryAtNanos;

    @Autowired
    public LinkCacheService(LinkCacheStore cacheStore, LinkMapper linkMapper, LinkBloomFilter bloomFilter,
                            @Value("${short-link.cache.local-max-size:10000}") long localMaxSize,
                            @Value("${short-link.cache.local-ttl:30s}") Duration localTtl,
                            @Value("${short-link.cache.recovery-interval:5s}") Duration recoveryInterval) {
        this(cacheStore, linkMapper, bloomFilter, localMaxSize, localTtl, recoveryInterval, System::nanoTime);
    }

    LinkCacheService(LinkCacheStore cacheStore, LinkMapper linkMapper, LinkBloomFilter bloomFilter,
                     long localMaxSize, Duration localTtl, Duration recoveryInterval, LongSupplier nanoTime) {
        if (localMaxSize <= 0) {
            throw new IllegalArgumentException("short-link.cache.local-max-size must be positive");
        }
        if (localTtl == null || localTtl.isZero() || localTtl.isNegative()) {
            throw new IllegalArgumentException("short-link.cache.local-ttl must be positive");
        }
        if (recoveryInterval == null || recoveryInterval.isZero() || recoveryInterval.isNegative()) {
            throw new IllegalArgumentException("short-link.cache.recovery-interval must be positive");
        }
        this.cacheStore = cacheStore;
        this.linkMapper = linkMapper;
        this.bloomFilter = bloomFilter;
        this.localCache = Caffeine.newBuilder()
                .maximumSize(localMaxSize)
                .expireAfterWrite(localTtl)
                .ticker(new Ticker() {
                    @Override
                    public long read() {
                        return nanoTime.getAsLong();
                    }
                })
                .build();
        this.recoveryIntervalNanos = recoveryInterval.toNanos();
        this.nanoTime = nanoTime;
    }

    public ShortLink get(String shortCode) {
        if (!redisEnabled) {
            tryRecoverIfDue();
        }
        if (redisEnabled) {
            if (bloomFilter != null && !bloomFilter.mightContain(shortCode)) {
                return null;
            }
            try {
                String encoded = cacheStore.get(shortCode);
                if (encoded != null) {
                    ShortLink cached = decode(encoded);
                    if (cached != null) {
                        return cached;
                    }
                }
            } catch (RuntimeException exception) {
                degrade(exception);
            }
        }
        if (!redisEnabled) {
            ShortLink cached = localCache.getIfPresent(shortCode);
            if (cached != null) {
                return cached;
            }
        }
        ShortLink link = linkMapper.selectByShortCode(shortCode);
        if (link != null) {
            put(link);
        }
        return link;
    }

    /** 新建、恢复或更新链接后写入最新值。Redis 正常时只写共享缓存，不在本地积累副本。 */
    public void put(ShortLink link) {
        if (link == null || link.getShortCode() == null) {
            return;
        }
        String shortCode = link.getShortCode();
        if (!redisEnabled) {
            tryRecoverIfDue();
        }
        if (redisEnabled) {
            try {
                cacheStore.put(shortCode, encode(link));
                return;
            } catch (RuntimeException exception) {
                degrade(exception);
            }
        }
        // Keep owner-only notes out of the redirect cache.
        localCache.put(shortCode, link.getRemark() == null ? link : decode(encode(link)));
        // 若恰好在写入期间恢复成功，恢复流程已经清理本地缓存；不要留下只在降级时使用的副本。
        if (redisEnabled) {
            localCache.invalidate(shortCode);
        }
    }

    /** 在数据库提交后使缓存失效。 */
    public void invalidate(String shortCode) {
        if (shortCode == null) {
            return;
        }
        localCache.invalidate(shortCode);
        if (!redisEnabled) {
            tryRecoverIfDue();
        }
        if (!redisEnabled) {
            return;
        }
        try {
            cacheStore.delete(shortCode);
        } catch (RuntimeException exception) {
            degrade(exception);
        }
    }

    public void afterCreate(ShortLink link) {
        if (link == null || link.getShortCode() == null) {
            return;
        }
        // 降级期间也必须补充 Bloom，否则 Redis 恢复后可能因 O(1) 预筛误判为不存在。
        if (bloomFilter != null) {
            bloomFilter.add(link.getShortCode());
        }
        put(link);
    }

    private synchronized void degrade(RuntimeException exception) {
        if (!redisEnabled) {
            return;
        }
        redisEnabled = false;
        localCache.invalidateAll();
        nextRecoveryAtNanos = nanoTime.getAsLong() + recoveryIntervalNanos;
        log.warn("Redis link cache unavailable; using bounded in-process cache (retry in {} ms): {}",
                recoveryIntervalNanos / 1_000_000, exception.getMessage());
    }

    private void tryRecoverIfDue() {
        if (recovering.get() || nanoTime.getAsLong() - nextRecoveryAtNanos < 0) {
            return;
        }
        if (!recovering.compareAndSet(false, true)) {
            return;
        }
        try {
            cacheStore.purgeAll();
            // 一次清理只保证清理已经扫描到的键；无论是否有并发写入，都丢弃本地旧副本，
            // 恢复后从 Redis 未命中时回源数据库，避免把降级期间的新状态锁在本地。
            nextRecoveryAtNanos = 0L;
            redisEnabled = true;
            localCache.invalidateAll();
            log.info("Redis link cache recovered; stale entries purged and local fallback cleared");
        } catch (RuntimeException exception) {
            nextRecoveryAtNanos = nanoTime.getAsLong() + recoveryIntervalNanos;
            log.warn("Redis link cache recovery check failed; keeping local fallback: {}",
                    exception.getMessage());
        } finally {
            recovering.set(false);
        }
    }

    long localCacheSize() {
        localCache.cleanUp();
        return localCache.estimatedSize();
    }

    String encode(ShortLink link) {
        String original = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(link.getOriginalUrl().getBytes(StandardCharsets.UTF_8));
        return link.getId() + "|" + link.getUserId() + "|" + link.getShortCode() + "|" + original
                + "|" + (Boolean.TRUE.equals(link.getEnabled()) ? "1" : "0")
                + "|" + (link.getExpiresAt() == null ? "" : link.getExpiresAt())
                + "|" + (link.getGroupId() == null ? "" : link.getGroupId());
    }

    ShortLink decode(String value) {
        try {
            String[] parts = value.split("\\|", -1);
            if (parts.length != 7) {
                return null;
            }
            ShortLink link = new ShortLink();
            link.setId(Long.valueOf(parts[0]));
            link.setUserId(Long.valueOf(parts[1]));
            link.setShortCode(parts[2]);
            link.setOriginalUrl(new String(Base64.getUrlDecoder().decode(parts[3]), StandardCharsets.UTF_8));
            link.setEnabled("1".equals(parts[4]));
            link.setExpiresAt(parts[5].isEmpty() ? null : LocalDateTime.parse(parts[5]));
            link.setGroupId(parts[6].isEmpty() ? null : Long.valueOf(parts[6]));
            return link;
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
