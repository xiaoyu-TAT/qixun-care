package com.zzyl.nursing.care;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** 直接执行增量建表语句。内存库仅省略 MySQL 的存储引擎设置。 */
class CareSchemaTest
{
    static void migrate(JdbcTemplate db) throws Exception
    {
        for (String name : new String[] { "31-care-tasks", "44-care-rotation" })
        {
            String script = Files.readString(Paths.get("../sql/" + name + ".sql"))
                .replaceAll("(?m)^--.*$", "").replaceAll("ENGINE=InnoDB[^;]+", "");
            for (String statement : script.split(";"))
                if (!statement.isBlank()) db.execute(statement);
        }
    }

    @Test
    void reapplyingMigrationPreservesTasksAndOnlyDeduplicatesWithinOneStay() throws Exception
    {
        var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:careSchema;MODE=MySQL;DB_CLOSE_DELAY=-1"));
        db.execute("create table check_in(id bigint primary key)");
        db.update("insert into check_in values (1),(2)");
        migrate(db);
        String insert = "insert into care_task(check_in_id, elder_id, plan_id, plan_name, project_id, project_name,"
            + " scheduled_at, due_at, shift_no) values (?, 4, 5, '合成计划', 6, '合成项目', "
            + "'2027-01-01 09:00:00','2027-01-01 10:00:00', 1)";
        db.update(insert, 1);
        String rotate = "insert into care_rotation(shift_no,base_user_id,day_no,user_id,operator_id) values(?,?,?,?,1)";
        db.update(rotate, 0, 7, 1, 8);
        migrate(db);
        assertEquals(8L, db.queryForObject("select user_id from care_rotation", Long.class));
        assertThrows(DuplicateKeyException.class, () -> db.update(rotate, 0, 7, 1, 7));
        assertThrows(DuplicateKeyException.class, () -> db.update(rotate, 2, 9, 1, 8));
        assertThrows(DataIntegrityViolationException.class, () -> db.update(rotate, 0, 7, 8, 7));
        assertThrows(DataIntegrityViolationException.class, () -> db.update(rotate, 3, 7, 2, 7));
        assertThrows(DuplicateKeyException.class, () -> db.update(insert, 1));
        assertThrows(DataIntegrityViolationException.class, () -> db.update(insert, 3));
        db.update(insert, 2);
        assertEquals(2, db.queryForObject("select count(*) from care_task where status=0 and version=0", Integer.class));
        db.update("insert into care_reminder(task_id, kind) values(1, 2)");
        assertThrows(DuplicateKeyException.class, () -> db.update("insert into care_reminder(task_id,kind) values(1,2)"));
    }
}
