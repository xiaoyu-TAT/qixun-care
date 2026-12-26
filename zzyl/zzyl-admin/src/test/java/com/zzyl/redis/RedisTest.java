package com.zzyl.redis;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.health.HealthReportStore;
import com.zzyl.framework.config.RedisConfig;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/** 显式开启后连接本地测试库。只装配 Redis，避免启动调度、数据源和 Web 服务。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_REDIS_TEST", matches = "true")
@SpringBootTest(classes = RedisTest.RedisOnly.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = { "spring.config.name=zzyl-redis-test", "spring.redis.host=127.0.0.1",
        "spring.redis.port=${ZZYL_REDIS_PORT:16380}", "spring.redis.password=${ZZYL_REDIS_PASSWORD}",
        "spring.redis.database=9", "spring.redis.timeout=2s" })
class RedisTest
{
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({ RedisAutoConfiguration.class, CacheAutoConfiguration.class })
    @Import({ RedisConfig.class, RedisCache.class })
    static class RedisOnly { }

    @Autowired
    private StringRedisTemplate redis;
    @Autowired
    private RedisCache cache;

    private final String prefix = "zzyl:exercise:" + UUID.randomUUID() + ":";
    private final List<String> keys = new ArrayList<>();

    private String key(String name)
    {
        String key = prefix + name;
        keys.add(key);
        return key;
    }

    @AfterEach
    void cleanUp()
    {
        if (!keys.isEmpty()) redis.delete(keys);
    }

    @Test
    void reportClaimIsExclusiveAndRetryKeepsDeadline()
    {
        String url = prefix + "report.pdf";
        String card = "000000195901010010";
        String key = "zzyl:healthReport:9:" + url;
        keys.add(key);
        HealthReportStore store = new HealthReportStore(null, redis);
        redis.opsForValue().set(key, card + "模拟报告", Duration.ofSeconds(30));
        assertThrows(ServiceException.class, () -> store.claim(8L, url, card));
        assertThrows(ServiceException.class, () -> store.claim(9L, url, "000000195901010020"));
        String text = store.claim(9L, url, card);
        assertEquals("模拟报告", text);
        assertThrows(ServiceException.class, () -> store.claim(9L, url, card));
        store.finish(9L, url, card, text, false);
        assertFalse(redis.opsForValue().get(key).contains(card));
        long ttl = redis.getExpire(key);
        assertTrue(ttl > 0 && ttl <= 30);
        assertEquals(text, store.claim(9L, url, card));
        store.finish(9L, url, card, text, true);
        assertFalse(redis.hasKey(key));
    }

    @Test
    void stringsAndConditionalWrites()
    {
        String key = key("visits");
        var values = redis.opsForValue();
        values.set(key, "3");
        assertEquals("3", values.get(key));
        assertEquals(4L, values.increment(key));
        values.set(key, "1", Duration.ofMinutes(1));
        assertTrue(redis.getExpire(key) > 0);
        String marker = key("marker");
        assertTrue(values.setIfAbsent(marker, "first", Duration.ofMinutes(1)));
        assertFalse(values.setIfAbsent(marker, "second", Duration.ofMinutes(1)));
        assertEquals("first", values.get(marker));
    }

    @Test
    void hashFields()
    {
        String key = key("level");
        HashOperations<String, String, String> hash = redis.opsForHash();
        hash.put(key, "name", "示例等级");
        hash.put(key, "fee", "100");
        assertEquals("示例等级", hash.get(key, "name"));
        assertEquals(Set.of("fee", "name"), hash.keys(key));
        assertEquals(Set.of("100", "示例等级"), Set.copyOf(hash.values(key)));
        assertEquals(1L, hash.delete(key, "fee"));
        assertNull(hash.get(key, "fee"));
    }

    @Test
    void listOrder()
    {
        String key = key("queue");
        var list = redis.opsForList();
        list.leftPushAll(key, "a", "b", "c");
        assertEquals(3L, list.size(key));
        assertEquals(List.of("c", "b", "a"), list.range(key, 0, -1));
        assertEquals("a", list.rightPop(key));
        assertEquals("c", list.leftPop(key));
    }

    @Test
    void setMembership()
    {
        String first = key("first"), second = key("second");
        var sets = redis.opsForSet();
        sets.add(first, "a", "a", "b");
        sets.add(second, "b", "c");
        assertEquals(2L, sets.size(first));
        assertEquals(Set.of("a", "b"), sets.members(first));
        assertEquals(Set.of("b"), sets.intersect(first, second));
        assertEquals(Set.of("a", "b", "c"), sets.union(first, second));
    }

    @Test
    void sortedSetRanking()
    {
        String key = key("rank");
        var scores = redis.opsForZSet();
        scores.add(key, "b", 2);
        scores.add(key, "a", 1);
        assertEquals(List.of("a", "b"), List.copyOf(scores.range(key, 0, -1)));
        assertEquals(3.0, scores.incrementScore(key, "a", 2));
        assertEquals(List.of("b", "a"), List.copyOf(scores.range(key, 0, -1)));
        assertEquals(1L, scores.remove(key, "a"));
    }

    @Test
    void slowQueryCannotRestoreStaleValuesAfterInvalidation()
    {
        // 序列化时为所有业务键加上本次测试前缀，隔离测试与应用数据。
        StringRedisTemplate isolated = new StringRedisTemplate(redis.getConnectionFactory());
        isolated.setKeySerializer(new StringRedisSerializer()
        {
            @Override
            public byte[] serialize(String name)
            {
                return super.serialize(prefix + name);
            }
        });
        String key = key("zzyl:nursingProject:all");
        NursingLookupCache lookups = new NursingLookupCache(isolated, new ObjectMapper());
        lookups.list(Region.PROJECT, String.class, () -> {
            // 在第一次回填之前插入一次写操作和一次新查询，确定性地模拟慢查询。
            lookups.invalidate(Region.PROJECT);
            lookups.list(Region.PROJECT, String.class, () -> List.of("新名称"));
            return List.of("旧名称");
        });
        List<String> confirmed = lookups.list(Region.PROJECT, String.class, () -> {
            throw new AssertionError("预期命中第二次查询的数据");
        });
        assertEquals(List.of("新名称"), confirmed);
        long ttl = redis.getExpire(key);
        assertTrue(ttl > 0 && ttl <= 300);
        lookups.invalidate(Region.PROJECT);
        assertFalse(redis.hasKey(key));
    }

    @Test
    void keyOperationsAndRuoYiCache()
    {
        String key = key("example");
        cache.setCacheObject(key, "护理计划", 1, TimeUnit.MINUTES);
        assertTrue(redis.hasKey(key));
        assertEquals(DataType.STRING, redis.type(key));
        assertEquals("护理计划", cache.getCacheObject(key));
        assertTrue(redis.expire(key, Duration.ofSeconds(30)));
        assertTrue(cache.getExpire(key) > 0);
        assertTrue(cache.deleteObject(key));
        assertFalse(redis.hasKey(key));
    }
}
