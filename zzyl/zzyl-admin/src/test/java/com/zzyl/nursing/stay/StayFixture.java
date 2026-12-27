package com.zzyl.nursing.stay;

import com.zzyl.nursing.assistant.data.mapper.AssistantDataMapper;
import com.zzyl.nursing.iot.mapper.MemberHealthMapper;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.mapper.ContractMapper;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

public abstract class StayFixture
{
    JdbcTemplate db;
    TransactionTemplate tx;
    SqlSessionTemplate sql;
    CheckInMapper stays;
    ContractMapper contracts;
    AssistantDataMapper assistant;
    MemberHealthMapper health;
    LocalDateTime now;

    public static LocalDateTime shanghaiNow()
    {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    }

    public static LocalDate shanghaiToday()
    {
        return shanghaiNow().toLocalDate();
    }

    @BeforeEach
    void setup() throws Exception
    {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
            + ";MODE=MySQL;DB_CLOSE_DELAY=-1;BUILTIN_ALIAS_OVERRIDE=TRUE");
        db = new JdbcTemplate(source);
        // H2 1.4 不支持 SET TIME ZONE，仅让本用例的内存库与部署的 MySQL 一样使用上海时间。
        String clock = StayFixture.class.getName();
        db.execute("create alias now for \"" + clock + ".shanghaiNow\"");
        db.execute("create alias current_timestamp for \"" + clock + ".shanghaiNow\"");
        db.execute("create alias current_date for \"" + clock + ".shanghaiToday\"");
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setTypeAliasesPackage("com.zzyl.nursing.domain");
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CheckInMapper.xml"),
            new ClassPathResource("mapper/nursing/ContractMapper.xml"),
            new ClassPathResource("mapper/nursing/AssistantDataMapper.xml"),
            new ClassPathResource("mapper/nursing/MemberHealthMapper.xml"),
            new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
            new ClassPathResource("mapper/nursing/FacilityMapper.xml"),
            new ClassPathResource("mapper/nursing/SmartBedMapper.xml"),
            new ClassPathResource("mapper/nursing/StayLifecycleMapper.xml"));
        sql = new SqlSessionTemplate(factory.getObject());
        stays = sql.getMapper(CheckInMapper.class);
        contracts = sql.getMapper(ContractMapper.class);
        assistant = sql.getMapper(AssistantDataMapper.class);
        health = sql.getMapper(MemberHealthMapper.class);
        now = db.queryForObject("select now()", LocalDateTime.class).withNano(0);
        db.execute("create table elder(id bigint primary key, bed_id bigint, bed_number varchar, name varchar,"
            + "status int, image varchar, update_by varchar, update_time timestamp)");
        db.execute("create table bed(id bigint primary key, room_id bigint, bed_number varchar, bed_status int,"
            + "update_by varchar, update_time timestamp)");
        db.execute("create table check_in(id bigint primary key, elder_id bigint, bed_id bigint, status int,"
            + "start_date timestamp, end_date timestamp, create_time timestamp, elder_name varchar default '合成甲',"
            + "id_card_no varchar default '000000000000000000', nursing_level_name varchar default '合成',"
            + "bed_number varchar default 'A', create_by varchar, update_by varchar, update_time timestamp)");
        db.execute("create table contract(id bigint primary key, check_in_id bigint unique, elder_id bigint, status int,"
            + "start_date timestamp, end_date timestamp, third_party_phone varchar, update_by varchar, update_time timestamp)");
        db.execute("create table family_member(id bigint, phone varchar)");
        db.execute("create table family_watch_link(id bigint, member_id bigint, check_in_id bigint)");
        db.execute("create table device(id bigint, bound_elder bigint, binding_version int, binding_time timestamp, iot_id varchar)");
        db.update("insert into family_member values(1,'合成电话')");
        db.update("insert into family_watch_link values(9,1,100)");
        db.update("insert into device values(1,3,1,?,'watch')", now.minusDays(10));
        db.update("insert into elder values(3,6,'A','合成甲',1,null,null,null)");
        db.update("insert into bed values(6,1,'A',1,null,null),(7,2,'B',0,null,null),(8,2,'C',0,null,null)");
        db.update("insert into check_in(id,elder_id,bed_id,status,start_date,end_date,create_time) values(100,3,6,0,?,?,?)",
            now.minusDays(2), now.plusDays(5), now.minusDays(1));
        db.update("insert into contract values(4,100,3,1,?,?,'合成电话',null,null)", now.minusDays(2), now.plusDays(5));
    }

    void historySchema() throws Exception
    {
        for (String command : migration("37-stay-lifecycle").split(";"))
            if (command.stripLeading().startsWith("CREATE TABLE")) db.execute(command);
    }

    static String migration(String name) throws Exception
    {
        return Files.readString(Paths.get("../sql/" + name + ".sql"))
            .replaceAll("(?m)^--.*$", "").replaceAll("ENGINE=InnoDB[^;]+", "");
    }
}
