package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.mapper.NursingLevelMapper;
import com.zzyl.nursing.mapper.NursingPlanMapper;
import com.zzyl.nursing.mapper.NursingProjectMapper;
import com.zzyl.nursing.service.impl.NursingLevelServiceImpl;
import com.zzyl.nursing.service.impl.NursingPlanServiceImpl;
import com.zzyl.nursing.service.impl.NursingProjectServiceImpl;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class NursingLookupServiceTest
{
    private static final String LEVEL = "zzyl:nursingLevel:all";
    private static final String PLAN = "zzyl:nursingPlan:all";
    private static final String PROJECT = "zzyl:nursingProject:all";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final HashOperations<String, String, String> hash = mock(HashOperations.class);
    private final NursingLookupCache cache = new NursingLookupCache(redis, new ObjectMapper());
    private final NursingPlanMapper planMapper = mock(NursingPlanMapper.class);
    private final NursingPlanServiceImpl plans = new NursingPlanServiceImpl(planMapper, cache);

    @Test
    void cachedListsAndOptionsUseDistinctKeysAndFields()
    {
        NursingLevelMapper levelMapper = mock(NursingLevelMapper.class);
        NursingProjectMapper projectMapper = mock(NursingProjectMapper.class);
        NursingLevelServiceImpl levels = new NursingLevelServiceImpl(levelMapper, cache);
        NursingProjectServiceImpl projects = new NursingProjectServiceImpl(projectMapper, cache);
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(hash.get(LEVEL, "NursingLevel")).thenReturn("[{\"name\":\"一级护理\"}]");
        when(hash.get(PLAN, "NursingPlan")).thenReturn("[{\"planName\":\"日常护理\"}]");
        when(hash.get(PLAN, "NursingOption")).thenReturn("[{\"name\":\"日常护理\",\"levelId\":7}]");
        when(hash.get(PROJECT, "NursingProjectVo")).thenReturn("[{\"label\":\"助餐\",\"value\":\"12\"}]");
        when(hash.get(PROJECT, "NursingOption")).thenReturn("[{\"name\":\"助餐\"}]");

        assertEquals("一级护理", levels.selectEnabledLevels().get(0).getName());
        assertEquals("日常护理", plans.selectAllPlans().get(0).getPlanName());
        assertEquals(7L, levels.selectPlanOptions().get(0).getLevelId());
        assertEquals("12", projects.selectAll().get(0).getValue());
        assertEquals("助餐", plans.selectProjectOptions().get(0).getName());
        verifyNoInteractions(levelMapper, planMapper, projectMapper);
    }

    @Test
    void bindingLevelForcesPlanListToReloadItsNewOwner()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(12L);
        when(planMapper.selectAllPlans()).thenReturn(List.of(plan));
        NursingLevel level = new NursingLevel();
        level.setPlanId(plan.getId());
        NursingLevelMapper writer = mock(NursingLevelMapper.class, insert -> {
            assertSame(level, insert.getArgument(0));
            level.setId(7L);
            plan.setLevelId(level.getId());
            return 1;
        });
        NursingLevelServiceImpl levels = new NursingLevelServiceImpl(writer, cache);

        // 仅在服务实际清除关联缓存后，下一次读取才会回源。
        AtomicReference<String> cached = new AtomicReference<>("[{\"id\":12}]");
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(hash.get(PLAN, "NursingPlan")).thenAnswer(call -> cached.get());
        when(redis.delete(List.of(LEVEL, PLAN))).thenAnswer(call -> {
            cached.set(null);
            return 1L;
        });

        assertNull(plans.selectAllPlans().get(0).getLevelId());
        verifyNoInteractions(planMapper);
        assertEquals(1, levels.insertNursingLevel(level));
        assertEquals(7L, plans.selectAllPlans().get(0).getLevelId());
        verify(planMapper).selectAllPlans();
    }
}
