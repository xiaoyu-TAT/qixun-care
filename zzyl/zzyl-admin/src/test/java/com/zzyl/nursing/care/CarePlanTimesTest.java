package com.zzyl.nursing.care;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** 从 22 号目录还原原始计划和明细，以实际排期规则验证 43 号修复。 */
class CarePlanTimesTest
{
    private final SingleConnectionDataSource source = new SingleConnectionDataSource("jdbc:h2:mem:;MODE=MySQL", true);
    private final JdbcTemplate db = new JdbcTemplate(source);

    @AfterEach
    void close()
    {
        source.destroy();
    }

    private void loadCatalog() throws IOException
    {
        String catalog = Files.readString(Path.of("../sql/22-care-catalog.sql"));
        db.execute("create table nursing_plan(id bigint primary key, sort_no int, plan_name varchar, status int, create_by bigint, remark varchar)");
        db.execute("create table nursing_level(plan_id bigint, name varchar, create_by bigint, description varchar)");
        db.execute("create table nursing_project(id bigint primary key, name varchar)");
        db.execute("create table nursing_project_plan(plan_id bigint, project_id bigint, execute_time varchar(50), "
            + "execute_cycle int, execute_frequency int, create_by bigint, update_by bigint, remark varchar, "
            + "primary key(plan_id,project_id))");
        assertEquals(0, migrate()); // 空库可能先运行 43，再按需导入 22。
        for (String table : List.of("care_plan", "care_service", "care_schedule"))
        {
            int start = catalog.indexOf("CREATE TEMPORARY TABLE " + table);
            int end = catalog.indexOf(';', catalog.indexOf("INSERT INTO " + table, start));
            for (String statement : catalog.substring(start, end).split(";"))
                db.execute(statement.replace(" DEFAULT CHARSET=utf8mb4", ""));
        }
        // 模拟库中已有其他目录，计划和项目编号与素材序号不同。
        db.update("insert into nursing_plan select 100+seq,seq,name,1,1,null from care_plan");
        db.update("insert into nursing_level select 100+seq,level_name,1,detail from care_plan");
        db.update("insert into nursing_project select 200+seq,name from care_service");
        int start = catalog.indexOf("INSERT INTO nursing_project_plan");
        assertEquals(36, db.update(catalog.substring(start, catalog.indexOf(';', start))));
    }

    private int migrate() throws IOException
    {
        // H2 以 MERGE 代替 UPDATE JOIN，默认字符串比较已区分大小写和尾部空格。
        String sql = Files.readString(Path.of("../sql/43-care-plan-times.sql"))
            .replaceAll("(?m)^--.*$", "").replace("SET NAMES utf8mb4;", "")
            .replaceFirst("UPDATE nursing_project_plan d\\s+JOIN ", "MERGE INTO nursing_project_plan d USING ")
            .replace("SET d.execute_time", "WHEN MATCHED THEN UPDATE SET d.execute_time")
            .replace(" AS BINARY)", " AS VARCHAR)");
        return db.update(sql);
    }

    @Test
    void allCatalogEntriesKeepFirstTimeAndExpandToTheirOriginalFrequency() throws IOException
    {
        loadCatalog();
        db.update("update nursing_plan set status=0 where id=106");
        assertEquals(21, migrate());
        assertEquals(0, migrate());
        assertEquals(0, db.queryForObject("select status from nursing_plan where id=106", Integer.class));
        var rows = db.queryForList("select s.*, d.* from care_schedule s join nursing_project_plan d "
            + "on d.plan_id=100+s.plan_no and d.project_id=200+s.item_no");
        assertEquals(36, rows.size());
        LocalDate start = LocalDate.of(2026, 6, 1); // 周一、月初。
        for (var row : rows)
        {
            int cycle = (int) row.get("CYCLE");
            int frequency = (int) row.get("FREQUENCY");
            String expression = (String) row.get("EXECUTE_TIME");
            assertEquals(cycle, row.get("EXECUTE_CYCLE"));
            assertEquals(frequency, row.get("EXECUTE_FREQUENCY"));
            List<LocalTime> slots = new ArrayList<>();
            int days = cycle == 0 ? 1 : cycle == 1 ? 7 : start.lengthOfMonth();
            for (int day = 0; day < days; day++)
                slots.addAll(CareSchedule.times(start, start.plusDays(day), cycle, frequency, expression));
            assertEquals(frequency, slots.size(), expression);
            Time first = (Time) row.get("AT_TIME");
            assertEquals(first.toLocalTime(), slots.get(0), expression);
            if (frequency == 1) assertEquals(first.toString(), expression);
            else assertThrows(IllegalArgumentException.class, () -> CareSchedule.parse(cycle, frequency, first.toString()));
        }
    }

    @Test
    void matchingNamesAndFirstTimesDoNotIdentifyAnImportedPlan() throws IOException
    {
        loadCatalog();
        db.update("delete from nursing_level where plan_id=105");
        db.update("update nursing_plan set sort_no=0 where id=103");
        db.update("update nursing_plan set remark='院内草稿' where id=104");
        db.update("update nursing_level set name='院内分级' where plan_id=102");
        db.update("update nursing_level set description='自定义' where plan_id=106");
        assertEquals(0, migrate());
    }

    @Test
    void customEditsAndSimilarNamesAreNotSeeds() throws IOException
    {
        loadCatalog();
        db.update("update nursing_plan set plan_name='自定义计划' where id=102");
        db.update("update nursing_plan set create_by=2 where id=103");
        db.update("update nursing_project set name='自定义沐浴' where id=206");
        db.update("update nursing_project_plan set execute_time='07:40' where plan_id=104 and project_id=202");
        db.update("update nursing_project_plan set execute_time='1/5@10:00' where plan_id=106 and project_id=204");
        db.update("update nursing_project_plan set execute_frequency=4 where plan_id=105 and project_id=202");
        db.update("update nursing_project_plan set execute_cycle=1 where plan_id=106 and project_id=202");
        db.update("update nursing_project_plan set update_by=2 where plan_id=106 and project_id=211");
        db.update("update nursing_project_plan set remark='自定义' where plan_id=105 and project_id=211");
        db.update("update nursing_project_plan set create_by=2 where plan_id=106 and project_id=203");
        String protectedRows = "select * from nursing_project_plan where plan_id in (102,103) "
            + "or project_id in (202,203,206,211) or (plan_id=106 and project_id=204) order by plan_id,project_id";
        var before = db.queryForList(protectedRows);
        assertEquals(7, migrate());
        assertEquals(before, db.queryForList(protectedRows));
    }
}
