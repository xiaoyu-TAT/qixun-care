package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import com.zzyl.nursing.domain.NursingLevel;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

class NursingLookupCacheTest
{
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final NursingLookupCache cache = new NursingLookupCache(redis, new ObjectMapper());

    @Test
    void typedHitDoesNotReadDatabase()
    {
        @SuppressWarnings("unchecked")
        HashOperations<String, String, String> hash = mock(HashOperations.class);
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(hash.get("zzyl:nursingLevel:all", "NursingLevel"))
            .thenReturn("[{\"id\":7,\"fee\":1200.25}]");
        List<NursingLevel> levels = cache.list(Region.LEVEL, NursingLevel.class, () -> {
            throw new AssertionError("缓存命中时不应访问数据库");
        });
        assertEquals(7L, levels.get(0).getId());
        assertEquals(new BigDecimal("1200.25"), levels.get(0).getFee());
    }

    @Test
    void redisFailureFallsBackWithoutHidingDatabaseErrors()
    {
        when(redis.opsForHash()).thenThrow(new RedisConnectionFailureException("离线"));
        assertEquals(List.of(), cache.list(Region.LEVEL, NursingLevel.class, List::of));
        assertThrows(IllegalStateException.class, () -> cache.room(1L, () -> {
            throw new IllegalStateException("查库失败");
        }));
    }

    @Test
    void boundOptionsAreClearedTogetherOnlyAfterCommit()
    {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try
        {
            cache.invalidate(Region.PLAN);
            cache.list(Region.LEVEL, NursingLevel.class, List::of);
            verifyNoInteractions(redis);
            TransactionSynchronizationUtils.triggerAfterCommit();
            verify(redis).delete(List.of("zzyl:nursingLevel:all", "zzyl:nursingPlan:all"));
        }
        finally
        {
            TransactionSynchronizationManager.clear();
        }
    }

    @Test
    void rollbackKeepsThePreviousEntries()
    {
        TransactionSynchronizationManager.initSynchronization();
        try
        {
            cache.invalidate(Region.ROOM);
            TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            verifyNoInteractions(redis);
        }
        finally
        {
            TransactionSynchronizationManager.clear();
        }
    }
}
