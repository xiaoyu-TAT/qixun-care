package com.zzyl.nursing.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.domain.Room;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 入住选项与价格的旁路缓存。床位占用、个人资料和写入校验不经过这里。
 *
 * @author zzyl
 */
@Component
public class NursingLookupCache
{
    public enum Region
    {
        /** 入住表单可选的启用护理等级。 */
        LEVEL("zzyl:nursingLevel:all"),
        /** 护理计划列表和带等级绑定信息的计划选项。 */
        PLAN("zzyl:nursingPlan:all"),
        /** 护理项目选择器使用的不同字段组合。 */
        PROJECT("zzyl:nursingProject:all"),
        /** 按房间编号缓存入住时展示的床位费。 */
        ROOM("zzyl:room:price");

        private final String key;

        Region(String key)
        {
            this.key = key;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(NursingLookupCache.class);
    private static final Logger METRICS = LoggerFactory.getLogger("qixun.metrics");
    private static final String TTL_SECONDS = "300";

    /** 一个哈希保存一组同时失效的数据。仅首次创建时设置期限，避免热点数据永不过期。 */
    private static final DefaultRedisScript<String> VERSION = new DefaultRedisScript<>(
        "local v = redis.call('hget', KEYS[1], '_version')\n" +
        "if v then return v end\n" +
        "redis.call('hset', KEYS[1], '_version', ARGV[1])\n" +
        "redis.call('expire', KEYS[1], ARGV[2])\n" +
        "return ARGV[1]", String.class);

    /** 查库期间若发生了提交或过期，旧查询不能把失效前的数据重新写回。 */
    private static final DefaultRedisScript<Long> FILL = new DefaultRedisScript<>(
        "if redis.call('hget', KEYS[1], '_version') ~= ARGV[1] then return 0 end\n" +
        "return redis.call('hset', KEYS[1], ARGV[2], ARGV[3])", Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public NursingLookupCache(StringRedisTemplate redis, ObjectMapper json)
    {
        this.redis = redis;
        this.json = json;
    }

    public <T> List<T> list(Region region, Class<T> itemType, Supplier<List<T>> query)
    {
        JavaType type = json.getTypeFactory().constructCollectionType(List.class, itemType);
        return load(region, itemType.getSimpleName(), type, query);
    }

    public Room room(Long id, Supplier<Room> query)
    {
        return load(Region.ROOM, id.toString(), json.constructType(Room.class), query);
    }

    private <T> T load(Region region, String field, JavaType type, Supplier<T> query)
    {
        if (TransactionSynchronizationManager.isActualTransactionActive())
        {
            METRICS.info("QX_METRIC CACHE {} BYPASS", region.name());
            return query.get();
        }
        List<String> keys = List.of(region.key);
        String version;
        String outcome = "MISS";
        try
        {
            String value = redis.<String, String>opsForHash().get(region.key, field);
            if (value != null)
            {
                try
                {
                    T hit = json.readValue(value, type);
                    if (hit != null)
                    {
                        METRICS.info("QX_METRIC CACHE {} HIT", region.name());
                        return hit;
                    }
                }
                catch (JsonProcessingException e)
                {
                    log.warn("缓存内容无法读取，将从数据库重新加载 {}", region);
                }
                outcome = "INVALID";
            }
            version = redis.execute(VERSION, keys, UUID.randomUUID().toString(), TTL_SECONDS);
        }
        catch (DataAccessException e)
        {
            METRICS.info("QX_METRIC CACHE {} READ_ERROR", region.name());
            log.warn("缓存读取失败，改为查库 {}", region);
            return query.get();
        }

        // 每次读取只计一次，回填失败作为独立事件，不重复计入命中率分母。
        METRICS.info("QX_METRIC CACHE {} {}", region.name(), outcome);
        T result = query.get();
        if (result != null && version != null)
        {
            try
            {
                redis.execute(FILL, keys, version, field, json.writeValueAsString(result));
            }
            catch (DataAccessException | JsonProcessingException e)
            {
                METRICS.info("QX_METRIC CACHE {} WRITE_ERROR", region.name());
                log.warn("缓存写入失败，保留查询结果 {}", region);
            }
        }
        return result;
    }

    public void invalidate(Region changed)
    {
        if (!TransactionSynchronizationManager.isSynchronizationActive())
        {
            clear(changed);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
        {
            @Override
            public void afterCommit()
            {
                clear(changed);
            }
        });
    }

    private void clear(Region changed)
    {
        // 等级含计划名，计划及其选项含已绑定等级，任一侧修改时一起失效。
        List<String> keys = changed == Region.LEVEL || changed == Region.PLAN
            ? List.of(Region.LEVEL.key, Region.PLAN.key) : List.of(changed.key);
        try
        {
            redis.delete(keys);
            METRICS.info("QX_METRIC CACHE {} CLEAR", changed.name());
        }
        catch (DataAccessException e)
        {
            METRICS.info("QX_METRIC CACHE {} CLEAR_ERROR", changed.name());
            log.warn("缓存清理失败，等待自动过期 {}", changed);
        }
    }
}
