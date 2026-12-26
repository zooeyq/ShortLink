package com.njust.shortlink.cache;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisLinkCacheStoreTests {

    @Test
    void everyWriteSetsTtlWithinConfiguredBaseAndJitter() {
        RecordingRedisTemplate redis = new RecordingRedisTemplate();
        Duration baseTtl = Duration.ofSeconds(100);
        Duration jitter = Duration.ofSeconds(10);
        RedisLinkCacheStore store = new RedisLinkCacheStore(redis, "sl:link:", baseTtl, jitter);

        for (int i = 0; i < 200; i++) {
            store.put("code-" + i, "value-" + i);
            Duration ttl = redis.ttls.get("sl:link:code-" + i);
            assertTrue(ttl != null && ttl.compareTo(baseTtl) >= 0
                    && ttl.compareTo(baseTtl.plus(jitter)) <= 0, "TTL 应在基础值到基础值+抖动之间");
        }
        assertEquals("value-0", store.get("code-0"), "get 和 put 必须使用同一缓存键");
    }

    @Test
    void zeroJitterKeepsExactTtlAndDeleteTargetsOnlyTheLinkKey() {
        RecordingRedisTemplate redis = new RecordingRedisTemplate();
        redis.values.put("sl:link:a", "value");
        redis.values.put("sl:link:other", "keep");
        RedisLinkCacheStore store = new RedisLinkCacheStore(redis, "sl:link:",
                Duration.ofMinutes(30), Duration.ZERO);

        store.put("new", "value");
        assertEquals(Duration.ofMinutes(30), redis.ttls.get("sl:link:new"));

        store.delete("a");
        assertNull(redis.values.get("sl:link:a"));
        assertEquals("keep", redis.values.get("sl:link:other"));
    }

    @Test
    void purgeUsesScanWithPrefixAndDeletesInBatches() {
        RecordingRedisTemplate redis = new RecordingRedisTemplate();
        redis.values.put("sl:other:1", "leave-me");
        redis.values.put("sl:rate:bucket", "leave-me-too");
        for (int i = 0; i < 1201; i++) {
            redis.values.put("sl:link:code-" + i, "value-" + i);
        }
        RedisLinkCacheStore store = new RedisLinkCacheStore(redis, "sl:link:",
                Duration.ofMinutes(30), Duration.ZERO);

        store.purgeAll();

        assertEquals("sl:link:*", redis.lastScanOptions.getPattern());
        assertEquals(500L, redis.lastScanOptions.getCount());
        assertTrue(redis.scanCursorClosed, "SCAN 游标必须关闭");
        assertEquals(List.of(500, 500, 201), redis.deleteBatches.stream().map(List::size).toList());
        assertTrue(redis.deleteBatches.stream().flatMap(List::stream).allMatch(key -> key.startsWith("sl:link:")));
        assertEquals(Map.of("sl:other:1", "leave-me", "sl:rate:bucket", "leave-me-too"), redis.values);
        assertFalse(redis.values.keySet().stream().anyMatch(key -> key.startsWith("sl:link:code-")));
    }

    private static final class RecordingRedisTemplate extends StringRedisTemplate {
        private final Map<String, String> values = new LinkedHashMap<>();
        private final Map<String, Duration> ttls = new LinkedHashMap<>();
        private final List<List<String>> deleteBatches = new ArrayList<>();
        private ScanOptions lastScanOptions;
        private boolean scanCursorClosed;

        @Override
        public ValueOperations<String, String> opsForValue() {
            return (ValueOperations<String, String>) Proxy.newProxyInstance(
                    ValueOperations.class.getClassLoader(),
                    new Class<?>[]{ValueOperations.class},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "get":
                                return values.get((String) args[0]);
                            case "set":
                                values.put((String) args[0], (String) args[1]);
                                if (args[2] instanceof Duration ttl) {
                                    ttls.put((String) args[0], ttl);
                                }
                                return null;
                            case "toString":
                                return "RecordingValueOperations";
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            case "equals":
                                return proxy == args[0];
                            default:
                                throw new UnsupportedOperationException(method.toString());
                        }
                    });
        }

        @Override
        public Boolean delete(String key) {
            deleteBatches.add(List.of(key));
            values.remove(key);
            ttls.remove(key);
            return true;
        }

        @Override
        public Long delete(Collection<String> keys) {
            List<String> batch = new ArrayList<>(keys);
            deleteBatches.add(batch);
            for (String key : batch) {
                values.remove(key);
                ttls.remove(key);
            }
            return (long) batch.size();
        }

        @Override
        public Cursor<String> scan(ScanOptions options) {
            lastScanOptions = options;
            String prefix = options.getPattern().substring(0, options.getPattern().length() - 1);
            List<String> matched = new ArrayList<>();
            for (String key : values.keySet()) {
                if (key.startsWith(prefix)) {
                    matched.add(key);
                }
            }
            Iterator<String> iterator = matched.iterator();
            return new Cursor<String>() {
                @Override
                public CursorId getId() {
                    return null;
                }

                @Override
                public long getCursorId() {
                    return 0L;
                }

                @Override
                public boolean isClosed() {
                    return scanCursorClosed;
                }

                @Override
                public long getPosition() {
                    return 0L;
                }

                @Override
                public boolean hasNext() {
                    return iterator.hasNext();
                }

                @Override
                public String next() {
                    return iterator.next();
                }

                @Override
                public void close() {
                    scanCursorClosed = true;
                }
            };
        }
    }
}
