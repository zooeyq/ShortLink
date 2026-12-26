package com.njust.shortlink.cache;

/**
 * 短码缓存值的存储操作。与编码和降级策略分开，便于替换存储实现和验证恢复流程。
 */
interface LinkCacheStore {
    String get(String shortCode);

    void put(String shortCode, String encodedValue);

    void delete(String shortCode);

    /**
     * 清除当前前缀下的全部短码缓存，用于从 Redis 故障恢复前排除过期值。
     */
    void purgeAll();
}
