package com.njust.shortlink.cache;

import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkCacheServiceTests {

    @Test
    void healthyRedisDoesNotAccumulateLocalCache() {
        FakeStore store = new FakeStore();
        RecordingMapper mapper = new RecordingMapper();
        MutableClock clock = new MutableClock();
        LinkCacheService service = service(store, mapper, null, 10, Duration.ofSeconds(30),
                Duration.ofSeconds(5), clock);
        ShortLink link = link("a", "https://example.com/a");
        mapper.rows.put("a", link);
        store.values.put("a", service.encode(link));

        assertEquals(link.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(0, mapper.reads);
        assertEquals(0, service.localCacheSize(), "Redis 正常时不应在进程内积累副本");

        store.failing = true;
        ShortLink updated = link("a", "https://example.com/a-v2");
        mapper.rows.put("a", updated);
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(1, mapper.reads);
        assertEquals(1, service.localCacheSize());

        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(1, mapper.reads, "降级期间应命中本地缓存");
    }

    @Test
    void failedRedisRecoversAfterCooldownAndPurgesStaleValuesBeforeReuse() {
        FakeStore store = new FakeStore();
        RecordingMapper mapper = new RecordingMapper();
        MutableClock clock = new MutableClock();
        LinkCacheService service = service(store, mapper, null, 10, Duration.ofSeconds(30),
                Duration.ofMillis(100), clock);
        ShortLink original = link("a", "https://example.com/v1");
        mapper.rows.put("a", original);
        store.values.put("a", service.encode(original));
        assertEquals(original.getOriginalUrl(), service.get("a").getOriginalUrl());

        ShortLink updated = link("a", "https://example.com/v2");
        mapper.rows.put("a", updated);
        store.failing = true;
        service.invalidate("a");
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        int readsAfterFallback = mapper.reads;
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(readsAfterFallback, mapper.reads);

        // 冷却期间不探测 Redis，继续使用本地降级缓存。
        clock.advance(Duration.ofMillis(99));
        store.failing = false;
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(0, store.purgeAttempts);
        assertEquals(readsAfterFallback, mapper.reads);

        // 到期后探测失败：仍在降级模式，并重新进入冷却。
        store.failing = true;
        clock.advance(Duration.ofMillis(1));
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(1, store.purgeAttempts);
        clock.advance(Duration.ofMillis(50));
        store.failing = false;
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(1, store.purgeAttempts);

        // 下一次探测成功：先清掉故障期间遗留的 Redis 旧值，再重新从数据库加载最新值。
        clock.advance(Duration.ofMillis(50));
        assertEquals(updated.getOriginalUrl(), service.get("a").getOriginalUrl());
        assertEquals(2, store.purgeAttempts);
        assertEquals("https://example.com/v2", service.decode(store.values.get("a")).getOriginalUrl(),
                "Redis 恢复后应写入最新值");
        assertEquals(readsAfterFallback + 1, mapper.reads);

        // 确认恢复后写入重新经过 Redis，而不是继续只更新本地降级缓存。
        int writesAfterRecovery = store.writes;
        ShortLink latest = link("a", "https://example.com/v3");
        mapper.rows.put("a", latest);
        service.put(latest);
        assertEquals(writesAfterRecovery + 1, store.writes);
        assertEquals("https://example.com/v3", service.decode(store.values.get("a")).getOriginalUrl());
        assertEquals(0, service.localCacheSize(), "Redis 恢复后本地副本应被清理，新的写入不再进入本地");
    }

    @Test
    void localFallbackHasBoundedCapacityAndExpires() {
        FakeStore store = new FakeStore();
        store.failing = true;
        RecordingMapper mapper = new RecordingMapper();
        MutableClock clock = new MutableClock();
        LinkCacheService service = service(store, mapper, null, 2, Duration.ofMillis(100),
                Duration.ofHours(1), clock);
        for (String code : List.of("a", "b", "c")) {
            mapper.rows.put(code, link(code, "https://example.com/" + code));
        }

        for (String code : List.of("a", "b", "c", "a", "b", "c")) {
            assertEquals("https://example.com/" + code, service.get(code).getOriginalUrl());
        }
        assertTrue(service.localCacheSize() <= 2, "本地降级缓存必须受 maximumSize 约束");
        int readsBeforeExpiry = mapper.reads;

        clock.advance(Duration.ofMillis(101));
        assertEquals(0, service.localCacheSize(), "本地降级缓存必须按写入时间过期");
        assertEquals("https://example.com/a", service.get("a").getOriginalUrl());
        assertTrue(mapper.reads > readsBeforeExpiry, "过期后必须重新回源数据库");
    }

    @Test
    void linksCreatedDuringOutageAreStillAddedToBloomFilter() {
        FakeStore store = new FakeStore();
        store.failing = true;
        RecordingMapper mapper = new RecordingMapper();
        MutableClock clock = new MutableClock();
        RecordingBloomFilter bloom = new RecordingBloomFilter();
        LinkCacheService service = service(store, mapper, bloom, 10, Duration.ofSeconds(30),
                Duration.ofSeconds(5), clock);
        ShortLink created = link("created-offline", "https://example.com/offline");

        service.afterCreate(created);

        assertEquals(List.of("created-offline"), bloom.added);
        assertEquals(1, service.localCacheSize());
        assertEquals(0, mapper.reads);
        assertEquals(created.getOriginalUrl(), service.get("created-offline").getOriginalUrl());
        assertEquals(0, mapper.reads);
    }

    private static LinkCacheService service(FakeStore store, RecordingMapper mapper, LinkBloomFilter bloom,
                                            long localMaxSize, Duration localTtl, Duration recoveryInterval,
                                            LongSupplier clock) {
        return new LinkCacheService(store, mapper, bloom, localMaxSize, localTtl, recoveryInterval, clock);
    }

    private static ShortLink link(String code, String url) {
        ShortLink link = new ShortLink();
        link.setId(1L);
        link.setUserId(2L);
        link.setShortCode(code);
        link.setOriginalUrl(url);
        link.setEnabled(true);
        return link;
    }

    private static final class MutableClock implements LongSupplier {
        private long nanos;

        @Override
        public long getAsLong() {
            return nanos;
        }

        void advance(Duration duration) {
            nanos += duration.toNanos();
        }
    }

    private static final class FakeStore implements LinkCacheStore {
        private final Map<String, String> values = new HashMap<>();
        private boolean failing;
        private int writes;
        private int purgeAttempts;

        @Override
        public String get(String shortCode) {
            failIfNeeded();
            return values.get(shortCode);
        }

        @Override
        public void put(String shortCode, String encodedValue) {
            failIfNeeded();
            writes++;
            values.put(shortCode, encodedValue);
        }

        @Override
        public void delete(String shortCode) {
            failIfNeeded();
            values.remove(shortCode);
        }

        @Override
        public void purgeAll() {
            purgeAttempts++;
            failIfNeeded();
            values.clear();
        }

        private void failIfNeeded() {
            if (failing) {
                throw new IllegalStateException("Redis unavailable");
            }
        }
    }

    private static final class RecordingMapper implements LinkMapper {
        private final Map<String, ShortLink> rows = new HashMap<>();
        private int reads;

        @Override
        public ShortLink selectByShortCode(String shortCode) {
            reads++;
            return rows.get(shortCode);
        }

        @Override
        public int insert(ShortLink shortLink) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<ShortLink> selectAll(Long userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ShortLink selectById(Long id, Long userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int updateEnabled(Long id, boolean enabled, Long userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int deleteById(Long id, Long userId) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class RecordingBloomFilter extends LinkBloomFilter {
        private final List<String> added = new ArrayList<>();

        private RecordingBloomFilter() {
            super(null, null, "test-bloom", 64, 1);
        }

        @Override
        public void add(String shortCode) {
            added.add(shortCode);
        }
    }
}
