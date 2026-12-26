package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 仅使用本轮流水线的临时 MySQL。全院汇总按增量校验，避免依赖其他回归用例的执行顺序。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class InsightMetricsMysqlIT
{
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 12, 10, 0);

    @Test
    void verifiesRealHealthAndOperationsMappings() throws Exception
    {
        String port = System.getenv("ZZYL_DB_PORT");
        assertTrue(port != null && port.matches("[0-9]{1,5}"));
        verify(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", System.getenv("ZZYL_DB_PASSWORD")));
    }

    void verify(DriverManagerDataSource source) throws Exception
    {
        String run = System.getenv("ZZYL_CI_RUN");
        assertTrue(run != null && run.matches("[0-9a-f]{32}"));
        var db = new JdbcTemplate(source);
        assertTrue(run.equals(db.queryForObject("select id from ci_instance", String.class)),
            "当前运行标记与临时数据库不匹配，已停止写入。");
        long id = 90000000L + Long.parseLong(run.substring(0, 6), 16);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
            new ClassPathResource("mapper/nursing/InsightMetricsMapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        var mapper = session.getMapper(InsightMetricsMapper.class);
        var health = new HealthMetrics(mapper);
        var operations = new OperationsMetrics(mapper);
        var window = new MetricWindow(30, NOW);
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            var before = operations.report(window);
            prepareStay(db, id);
            prepareReadings(db, id);
            prepareServices(db, id);
            // JdbcTemplate 写入不会让同一事务内的 MyBatis 一级缓存失效。
            session.clearCache();
            verifyHealth(health, id);
            db.update("delete from sys_user_role where user_id=?", id);
            session.clearCache();
            assertTrue(health.residents(id, false, NOW).isEmpty());
            assertEquals(403, assertThrows(ServiceException.class, () -> health.report(id, false, id, window)).getCode());
            verifyOperations(before, operations.report(window));
        });
        assertEquals(0, db.queryForObject("select count(*) from check_in where id=?", Integer.class, id));
        assertEquals(0, db.queryForObject("select count(*) from device_data where device_id=?", Integer.class, id));
        assertEquals(0, db.queryForObject("select count(*) from care_order where check_in_id=?", Integer.class, id));
    }

    private void verifyHealth(HealthMetrics health, long id)
    {
        var week = new MetricWindow(7, NOW);
        assertEquals(403, assertThrows(ServiceException.class, () -> health.report(id + 1, false, id, week)).getCode());
        var result = health.report(id, false, id, week);
        assertEquals(3, result.getEligibleDays());
        var heart = result.getIndicators().get(0);
        assertEquals(3, heart.getSamples());
        assertEquals(2, heart.getValidDays());
        assertEquals(1, heart.getMissingDays());
        assertEquals(new BigDecimal("74.00"), heart.getAverage());
        assertNull(heart.getDays().get(5).getAverage());
        assertEquals(new BigDecimal("76.00"), heart.getDays().get(6).getAverage());
    }

    private void verifyOperations(OperationsMetrics.Report before, OperationsMetrics.Report after)
    {
        assertEquals(30, after.getDays().size());
        assertEquals(before.getBeds().getTotal() + 2, after.getBeds().getTotal());
        assertEquals(before.getBeds().getOccupied() + 1, after.getBeds().getOccupied());
        var old = before.getTotal();
        var current = after.getTotal();
        assertEquals(old.getAdmissions() + 1, current.getAdmissions());
        assertEquals(old.getDueTasks() + 2, current.getDueTasks());
        assertEquals(old.getCompletedTasks() + 1, current.getCompletedTasks());
        assertEquals(old.getAbnormalTasks() + 1, current.getAbnormalTasks());
        assertEquals(old.getResponseCount() + 1, current.getResponseCount());
        assertEquals(old.getResponseSeconds() + 25, current.getResponseSeconds());
        assertEquals(old.getCompletedVisits() + 1, current.getCompletedVisits());
        assertEquals(old.getExpiredVisits() + 1, current.getExpiredVisits());
        assertEquals(old.getOrders() + 3, current.getOrders());
        assertEquals(old.getCancelledOrders() + 1, current.getCancelledOrders());
        assertEquals(old.getOrderAmount().add(new BigDecimal("25.10")), current.getOrderAmount());
        assertEquals(old.getBilledAmount().add(new BigDecimal("25.10")), current.getBilledAmount());
        assertEquals(old.getConfirmedAmount().add(new BigDecimal("21.08")), current.getConfirmedAmount());
        assertEquals(before.getDays().get(28).getBilledAmount().add(new BigDecimal("21.08")),
            after.getDays().get(28).getBilledAmount());
    }

    private void prepareStay(JdbcTemplate db, long id)
    {
        String name = "统计合成" + id;
        db.update("insert into floor(id,name) values(?,?)", id, name);
        db.update("insert into room_type(id,name,bed_count,price) values(?,?,2,0)", id, name);
        db.update("insert into room(id,floor_id,room_type_id,code) values(?,?,?,?)", id, id, id, name);
        db.update("insert into bed(id,room_id,bed_number,bed_status) values(?,?,?,1),(?,?,?,0)",
            id, id, name, id + 1, id, name + "乙");
        db.update("insert into elder(id,name,id_card_no,sex,birthday,bed_id) values(?,?,?,0,'1950-01-01',?)",
            id, name, name, id);
        db.update("insert into check_in(id,elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,"
            + "bed_id,bed_number,create_time) values(?,?,?,?,'2027-01-08','2027-02-01',?,?,?,'2027-01-09')",
            id, name, id, name, name, id, name);
        db.update("insert into contract(check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status) "
            + "values(?,?,?,?,?,'ci','合成家属','ci','2027-01-01','2027-01-10','2027-02-01',1)",
            id, id, name, name, name);
        db.update("insert into sys_user(user_id,user_name,nick_name) values(?,?,?)", id, "metrics" + id, name);
        db.update("insert into sys_user_role(user_id,role_id) select ?,role_id from sys_role where role_key='iot_nurse'", id);
        db.update("insert into care_duty(check_in_id,shift_no,user_id,operator_id) values(?,1,?,?)", id, id, id);
    }

    private void prepareReadings(JdbcTemplate db, long id)
    {
        String code = "metrics" + id;
        db.update("insert into device(id,iot_id,node_id,device_name,product_key,product_name,location_type,"
            + "physical_location_type,binding_location,device_description,remark,create_by,binding_time,binding_version)"
            + " values(?,?,?,?,'ci','合成手表',0,-1,?,'ci','ci','ci','2027-01-10 12:00',3)", id, code, code, code, id);
        db.update("insert into device_data(device_id,binding_version,iot_id,device_name,product_key,product_name,"
            + "service_id,function_id,access_location,location_type,physical_location_type,binding_location,"
            + "device_description,data_value,alarm_time) select ?,x.ver,?,?,'ci','合成手表','watch_services',"
            + "'HeartRate','ci',0,-1,?,'ci',x.reading,x.at_time from ("
            + "select 3 as ver,'70' as reading,'2027-01-10 12:00' as at_time "
            + "union all select 3,'74','2027-01-12 09:00' union all select 3,'78','2027-01-12 10:00' "
            + "union all select 3,'未知','2027-01-11 09:00' union all select 2,'88','2027-01-11 08:00' "
            + "union all select 3,'99','2027-01-10 11:59' union all select 3,'99','2027-01-12 10:01') x",
            id, code, code, id);
        db.update("insert into alert_data(alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,data_value,alert_reason,type,create_time,claimed_at,status,claimed_by)"
            + " values(?,1,'合成规则','2027-01-12','2027-01-12',?,3,?,?,'ci','合成手表','ci','合成指标','ci',"
            + "0,-1,'ci','0','合成记录',1,'2027-01-12','2027-01-12 00:00:25',2,?)", id, id, code, code, id);
    }

    private void prepareServices(JdbcTemplate db, long id)
    {
        db.update("insert into care_task(check_in_id,elder_id,project_id,project_name,plan_id,plan_name,scheduled_at,"
            + "due_at,status,executed_at,shift_no) values(?,?,1,'合成护理',1,'合成计划','2027-01-11 07:00',"
            + "'2027-01-11 08:00',2,'2027-01-11 07:05',0),(?,?,1,'合成护理',1,'合成计划','2027-01-12 07:00',"
            + "'2027-01-12 08:00',1,'2027-01-12 07:05',0)", id, id, id, id);
        db.update("insert into family_member(id,open_id,name,phone) values(?,?,'合成家人','ci')", id, "metrics" + id);
        db.update("insert into family_watch_link(id,member_id,check_in_id,remark) values(?,?,?,'ci')", id, id, id);
        db.update("insert into reservation(member_id,visit_time,status,completed_at,completed_by) "
            + "values(?,'2027-01-12 09:30',0,null,null),(?,'2027-01-12 09:00',1,'2027-01-12 09:03',?)", id, id, id);
        String order = "insert into care_order(id,member_id,elder_id,check_in_id,link_id,project_id,project_name,"
            + "unit,amount,service_time,status,request_id,create_time,completed_at,completed_by,cancel_time)"
            + " values(?,?,?,?,?,1,'合成项目','次',?,?,?,?,'2027-01-10',?,?,?)";
        db.update(order, id, id, id, id, id, "21.08", "2027-01-11 07:00", 1, "first", "2027-01-11 07:03", id, null);
        db.update(order, id + 1, id, id, id, id, "4.02", "2027-01-12 07:00", 1, "next", "2027-01-12 07:03", id, null);
        db.update(order, id + 2, id, id, id, id, "20.00", "2027-01-13", 2, "cancelled", null, null, "2027-01-11");
        db.update("insert into care_bill(order_id,amount,create_time,confirmed_at) values(?,21.08,'2027-01-11 07:03',"
            + "'2027-01-12'),(?,4.02,'2027-01-12 07:03',null)", id, id + 1);
    }
}
