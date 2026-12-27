package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.github.pagehelper.autoconfigure.PageHelperAutoConfiguration;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.service.impl.NursingPlanServiceImpl;
import com.zzyl.framework.config.ApplicationConfig;
import com.zzyl.framework.config.MybatisPlusConfig;
import com.zzyl.framework.interceptor.MyMetaObjectHandler;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.domain.NursingProject;
import com.zzyl.nursing.mapper.NursingLevelMapper;
import com.zzyl.nursing.mapper.NursingPlanMapper;
import com.zzyl.nursing.mapper.NursingProjectMapper;

/** 只加载持久层，验证实际 XML 和通用 CRUD 能共用一个会话工厂。 */
@SpringBootTest(classes = NursingPersistenceTest.Persistence.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class NursingPersistenceTest
{
    @Configuration(proxyBeanMethods = false)
    @Import({ ApplicationConfig.class, MybatisPlusConfig.class, MyMetaObjectHandler.class })
    @ImportAutoConfiguration({ MybatisPlusAutoConfiguration.class, PageHelperAutoConfiguration.class })
    static class Persistence
    {
        @Bean
        DataSource dataSource()
        {
            return new DriverManagerDataSource("jdbc:h2:mem:nursing;MODE=MySQL;DB_CLOSE_DELAY=-1");
        }
    }

    @Autowired private SqlSessionFactory factory;
    @Autowired private NursingProjectMapper projects;
    @Autowired private NursingPlanMapper plans;
    @Autowired private NursingLevelMapper levels;

    @AfterEach
    void clearContext()
    {
        SecurityContextHolder.clearContext();
        PageHelper.clearPage();
    }

    @Test
    void mapsGeneratedIdsAndFillsAuditFieldsWithoutChangingXmlPagination()
    {
        JdbcTemplate db = new JdbcTemplate(factory.getConfiguration().getEnvironment().getDataSource());
        String audit = "id bigint auto_increment primary key, status int, remark varchar(255), "
                + "create_time timestamp, update_time timestamp, create_by varchar(50), update_by varchar(50)";
        db.execute("create table nursing_project (" + audit + ", name varchar(100), order_no int, unit varchar(50), "
                + "price decimal(10,2), image varchar(255), nursing_requirement varchar(255))");
        db.execute("create table nursing_plan (" + audit + ", sort_no int, plan_name varchar(255))");
        db.execute("create table nursing_level (" + audit + ", name varchar(50), plan_id bigint, "
                + "fee decimal(10,2), description varchar(255))");
        LoginUser user = new LoginUser();
        user.setUserId(27L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        NursingProject first = new NursingProject();
        first.setName("测试项目");
        first.setImage("test.png");
        first.setStatus(1);
        first.setCreateBy("client");
        projects.insert(first);
        assertNotNull(first.getId());
        assertEquals("27", first.getCreateBy());
        assertNotNull(first.getCreateTime());

        user.setUserId(36L);
        first.setImage(null);
        first.setCreateBy("client");
        first.setUpdateTime(new Date(0));
        first.setUpdateBy("client");
        assertEquals(1, projects.updateById(first));
        NursingProject updated = projects.selectById(first.getId());
        assertNull(updated.getImage());
        assertEquals("27", updated.getCreateBy());
        assertEquals("36", updated.getUpdateBy());
        assertTrue(updated.getUpdateTime().after(new Date(0)));

        NursingProject second = new NursingProject();
        second.setName("测试项目二");
        projects.insert(second);
        PageHelper.startPage(1, 1);
        PageInfo<NursingProject> page = new PageInfo<>(projects.selectNursingProjectList(new NursingProject()));
        assertEquals(2, page.getTotal());
        assertEquals(1, page.getList().size());
        assertEquals(2, projects.deleteBatchIds(List.of(first.getId(), second.getId())));

        NursingPlan plan = new NursingPlan();
        plan.setPlanName("计划");
        plan.setStatus(0);
        plan.setSortNo(31);
        plan.setRemark("原备注");
        plans.insert(plan);
        NursingLevel level = new NursingLevel();
        level.setPlanId(plan.getId());
        level.setName("等级");
        level.setFee(BigDecimal.TEN);
        levels.insert(level);
        assertEquals("计划", levels.selectNursingLevelById(level.getId()).getPlanName());
        verifyStatusOnlyActivation(db, plan.getId());
    }

    private void verifyStatusOnlyActivation(JdbcTemplate db, Long id)
    {
        db.execute("create table nursing_project_plan (id bigint primary key, plan_id bigint, project_id bigint, "
            + "execute_time varchar(50), execute_cycle int, execute_frequency int, remark varchar(255))");
        db.update("insert into nursing_project(id, name, status) values (42, '合成项目', 1)");
        db.update("insert into nursing_project_plan values (17, ?, 42, '  早餐后  ', 0, 2, '旧明细')", id);
        var service = new NursingPlanServiceImpl(plans, org.mockito.Mockito.mock(NursingLookupCache.class));
        NursingPlan toggle = new NursingPlan();
        toggle.setId(id);
        toggle.setStatus(1);
        String message = assertThrows(ServiceException.class, () -> service.updateNursingPlan(toggle)).getMessage();
        assertTrue(message.contains("合成项目") && message.contains("42"));
        assertEquals(0, plans.selectById(id).getStatus());
        assertEquals("  早餐后  ", plans.selectNursingPlanById(id).getNursingProjectPlanList().get(0).getExecuteTime());
        db.update("update nursing_project_plan set execute_time='08:00、18:00' where id=17");
        NursingPlan retry = new NursingPlan();
        retry.setId(id);
        retry.setStatus(1);
        assertEquals(1, service.updateNursingPlan(retry));
        NursingPlan enabled = plans.selectNursingPlanById(id);
        assertEquals(1, enabled.getStatus());
        assertEquals(31, enabled.getSortNo());
        assertEquals("原备注", enabled.getRemark());
        assertEquals("旧明细", enabled.getNursingProjectPlanList().get(0).getRemark());
    }
}
