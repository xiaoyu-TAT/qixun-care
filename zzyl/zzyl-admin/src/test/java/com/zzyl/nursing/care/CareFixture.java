package com.zzyl.nursing.care;

import com.zzyl.nursing.care.mapper.CareTaskMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** 每个用例独立的合成入住，使用真实 SQL 映射。 */
final class CareFixture
{
    static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 12, 10, 0);

    final JdbcTemplate db;
    final TransactionTemplate tx;
    final CareTaskMapper mapper;

    CareFixture() throws Exception
    {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        db = new JdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"));
        mapper = new SqlSessionTemplate(factory.getObject()).getMapper(CareTaskMapper.class);
        db.execute("create table check_in(id bigint primary key, elder_id bigint, bed_id bigint, "
            + "status int, start_date timestamp, end_date timestamp, create_time timestamp)");
        db.execute("create table check_in_config(check_in_id bigint primary key, nursing_level_id bigint)");
        db.execute("create table elder(id bigint primary key, bed_id bigint, status int, name varchar)");
        db.execute("create table bed(id bigint primary key, bed_status int, bed_number varchar)");
        db.execute("create table contract(check_in_id bigint primary key, elder_id bigint, status int, "
            + "start_date timestamp, end_date timestamp, third_party_phone varchar)");
        db.execute("create table nursing_level(id bigint primary key, plan_id bigint, status int)");
        db.execute("create table nursing_plan(id bigint primary key, plan_name varchar, status int)");
        db.execute("create table nursing_project(id bigint primary key, name varchar, status int)");
        db.execute("create table nursing_project_plan(plan_id bigint, project_id bigint, execute_time varchar, "
            + "execute_cycle int, execute_frequency int, create_time timestamp, update_time timestamp)");
        db.update("insert into check_in values(100, 3, 6, 0, '2027-01-10', '2027-02-10', '2027-01-11')");
        db.execute("alter table check_in add elder_name varchar default '合成长者'");
        db.execute("alter table check_in add bed_number varchar default 'S-1'");
        db.update("insert into elder values (3, 6, 1, '合成长者')");
        db.update("insert into bed values (6, 1, 'S-1')");
        db.update("insert into contract values(100,3,1,'2027-01-10','2027-02-10','示例联系方式')");
        db.update("insert into check_in_config values(100, 9)");
        db.update("insert into nursing_level values(9, 11, 1)");
        db.update("insert into nursing_plan values(11,'合成计划',1)");
        db.update("insert into nursing_project values(21,'早晚照护',1), (22,'停用项目',0), (23,'日期待定',1)");
        db.update("insert into nursing_project_plan values (11,21,'07:00、20:00',0,2,null,null),"
            + " (11,22,'07:00',0,1,null,null), (11,23,'17:00',0,3,null,null)");
        db.execute("create table sys_user(user_id bigint primary key, nick_name varchar, status int, del_flag int)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_role(role_id bigint primary key, role_key varchar, status int, del_flag int)");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table sys_menu(menu_id bigint primary key, perms varchar, status int)");
        db.execute("create table nursing_elder(elder_id bigint, nursing_id bigint)");
        db.update("insert into sys_user values (7,'甲',0,0),(8,'乙',0,0),(9,'丙',1,0),(10,'丁',0,0)");
        db.update("insert into sys_role values (1,'iot_nurse',0,0),(2,'iot_repair',0,0)");
        db.update("insert into sys_user_role values (7,1),(8,1),(9,1),(10,2)");
        db.update("insert into sys_menu values (1,'nursing:care:list',0),(2,'nursing:care:execute',0)");
        db.update("insert into sys_role_menu values (1,1),(1,2)");
        db.update("insert into nursing_elder values (3,8),(3,9)");
        CareSchemaTest.migrate(db);
    }

    <T> T transaction(Supplier<T> fn)
    {
        return tx.execute(status -> fn.get());
    }

    static void rotate(JdbcTemplate db, int shift, long base, long operator, long... week)
    {
        if (week.length != 7) throw new IllegalArgumentException("请按周一至周日提供七天排班。");
        for (int day = 1; day <= 7; day++)
            db.update("insert into care_rotation(shift_no,base_user_id,day_no,user_id,operator_id) values(?,?,?,?,?)",
                shift, base, day, week[day - 1], operator);
    }

    static <T> List<T> concurrent(int size, Callable<T> fn) throws Exception
    {
        var barrier = new CyclicBarrier(size);
        var pool = Executors.newFixedThreadPool(size);
        try
        {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < size; i++) futures.add(pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return fn.call();
            }));
            List<T> values = new ArrayList<>();
            for (var future : futures) values.add(future.get(15, TimeUnit.SECONDS));
            return values;
        }
        finally
        {
            pool.shutdownNow();
        }
    }
}
