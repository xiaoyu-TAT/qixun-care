package com.zzyl.nursing.care;

import java.util.Locale;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** 显式运行的离线调度基准。每个规模独立建库，计时段只包含一轮读取和逐入住提交。 */
class CareSchedulingBenchmark
{
    @Test
    void measure() throws Exception
    {
        measure(false);
        measure(true);
    }

    private void measure(boolean rotation) throws Exception
    {
        for (int size : new int[] {100, 500, 1000, 3000})
        {
            CareFixture f = new CareFixture();
            seed(f, size);
            if (rotation) CareFixture.rotate(f.db, 0, 7, 15, 7, 8, 7, 7, 7, 7, 7);
            CarePlanner planner = new CarePlanner(f.mapper, 60);
            String version = f.db.queryForObject("select h2version()", String.class);
            for (int round = 0; round < 3; round++)
            {
                f.db.execute("set query_statistics true");
                long start = System.nanoTime();
                CarePlanner.Result result = new CarePlanner.Result();
                int failed = 0;
                for (Long id : f.mapper.stays(NOW))
                {
                    try
                    {
                        result.add(f.transaction(() -> planner.generate(id, NOW)));
                    }
                    catch (RuntimeException failure)
                    {
                        failed++;
                    }
                }
                long elapsed = System.nanoTime() - start;
                long sql = f.db.queryForObject("select sum(execution_count) from information_schema.query_statistics "
                    + "where lower(trim(sql_statement)) like 'select %' or lower(trim(sql_statement)) like 'insert %' "
                    + "or lower(trim(sql_statement)) like 'update %' or lower(trim(sql_statement)) like 'delete %'", Long.class);
                f.db.execute("set query_statistics false");
                System.out.printf(Locale.ROOT, "H2 %s rotation=%b stays=%d round=%d SQL=%d ms=%.1f created=%d failed=%d skipped=%d%n",
                    version, rotation, size, round, sql, elapsed / 1_000_000.0, result.getCreated(), failed, result.getInvalid().size());
                assertEquals(0, failed);
                assertEquals(0, result.getInvalid().size());
                // 轮班与固定岗共用一条分工查询，暖轮无需读取分工。
                assertEquals(1L + (round == 0 ? 9 : 4) * size, sql);
                assertEquals(round == 0 ? size * 3 : 0, result.getCreated());
                assertEquals(size * 3, f.db.queryForObject("select count(*) from care_task", Integer.class));
                assertEquals(size, f.db.queryForObject("select count(*) from care_task where shift_no=0 and assignee_id=?",
                    Integer.class, rotation ? 8L : 7L));
                assertEquals(size, f.db.queryForObject("select count(*) from care_reminder", Integer.class));
                assertEquals(size, f.db.queryForObject("select count(*) from care_transfer", Integer.class));
            }
        }
    }

    private void seed(CareFixture f, int size)
    {
        String range = " from system_range(101," + (size + 99) + ")";
        f.db.update("insert into check_in(id, elder_id, bed_id, status, start_date, end_date, create_time) "
            + "select x,x,x,0,'2027-01-10','2027-02-10','2027-01-11'" + range);
        f.db.update("insert into elder select x,x,1,'合成长者'" + range);
        f.db.update("insert into bed select x,1,'合成床位'" + range);
        f.db.update("insert into contract select x,x,1,'2027-01-10','2027-02-10',null" + range);
        f.db.update("insert into check_in_config select x,9" + range);
        f.db.update("update nursing_project_plan set execute_time='14:00', execute_frequency=1 where project_id=23");
        f.db.update("insert into care_duty select id,0,7,1,'2027-01-11' from check_in");
    }
}
