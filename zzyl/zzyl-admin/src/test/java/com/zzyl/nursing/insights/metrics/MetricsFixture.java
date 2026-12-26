package com.zzyl.nursing.insights.metrics;

import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

final class MetricsFixture
{
    static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 12, 10, 0);

    final JdbcTemplate db;
    final InsightMetricsMapper mapper;

    MetricsFixture() throws Exception
    {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        db = new JdbcTemplate(source);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
            new ClassPathResource("mapper/nursing/InsightMetricsMapper.xml"));
        mapper = new SqlSessionTemplate(factory.getObject()).getMapper(InsightMetricsMapper.class);
        db.execute("create table bed(id bigint, bed_status int)");
        db.execute("create table elder(id bigint, bed_id bigint, status int)");
        db.execute("create table check_in(id bigint, elder_id bigint, elder_name varchar, bed_id bigint, bed_number varchar,"
            + "status int, start_date timestamp, end_date timestamp, create_time timestamp)");
        db.execute("create table contract(check_in_id bigint, elder_id bigint, status int, start_date timestamp, end_date timestamp)");
        db.execute("create table sys_user(user_id bigint, status varchar, del_flag varchar)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_role(role_id bigint, role_key varchar, status varchar, del_flag varchar)");
        db.execute("create table sys_menu(menu_id bigint, perms varchar, status varchar)");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table care_duty(check_in_id bigint, shift_no int, user_id bigint)");
        db.execute("create table care_task(check_in_id bigint, assignee_id bigint, pending_to_id bigint, status int,"
            + "scheduled_at timestamp, executed_at timestamp)");
        db.update("insert into bed values(1,1),(2,1),(3,0)");
        db.update("insert into elder values(11,1,1),(12,2,1)");
        db.update("insert into check_in values(21,11,'示例甲',1,'测试床位甲',0,'2027-01-08','2027-02-01','2027-01-09'),"
            + "(22,12,'示例乙',2,'测试床位乙',0,'2026-11-01','2027-02-01','2026-11-01'),"
            + "(23,11,'示例甲',1,'测试床位甲',1,'2026-11-01','2027-01-08','2026-11-01')");
        db.update("insert into contract values(21,11,1,'2027-01-10','2027-02-01'),(22,12,1,'2026-11-01','2027-02-01')");
        db.update("insert into sys_user values(3,'0','0'),(4,'0','0')");
        db.update("insert into sys_role values(1,'iot_nurse','0','0'),(2,'staff','0','0')");
        db.update("insert into sys_user_role values(3,1),(4,1),(4,2)");
        db.update("insert into sys_menu values(1,'nursing:care:list','0'),(2,'nursing:care:execute','0')");
        db.update("insert into sys_role_menu values(1,1),(1,2),(2,1),(2,2)");
        db.update("insert into care_duty values(23,1,3),(22,0,3),(21,1,4)");
    }
}
