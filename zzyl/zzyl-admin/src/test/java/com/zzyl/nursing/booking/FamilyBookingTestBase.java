package com.zzyl.nursing.booking;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.core.context.SecurityContextHolder;

abstract class FamilyBookingTestBase extends BookingTestBase
{
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    final LocalDate day = LocalDate.now(ZONE).plusDays(1);

    @BeforeEach
    void bindCurrentStay()
    {
        db.execute("create table if not exists family_member(id bigint primary key, phone varchar)");
        db.execute("create table if not exists elder(id bigint primary key, name varchar, status int, bed_id bigint)");
        db.execute("create table if not exists check_in(id bigint primary key, elder_id bigint, bed_id bigint, "
            + "status int, start_date timestamp, end_date timestamp, bed_number varchar default '合成床位')");
        db.execute("create table if not exists contract(id bigint primary key, check_in_id bigint, elder_id bigint, "
            + "status int, start_date timestamp, end_date timestamp, third_party_phone varchar)");
        db.execute("create table if not exists family_watch_link(id bigint primary key, member_id bigint, check_in_id bigint)");
        for (String table : new String[]{"family_watch_link", "contract", "check_in", "elder", "family_member"})
            db.update("delete from " + table);
        for (int i = 1; i <= 8; i++) db.update("insert into family_member values(?,?)", i, "测试联系" + i);
        db.update("insert into elder values (42,'合成长者',1,5)");
        db.update("insert into check_in(id,elder_id,bed_id,status,start_date,end_date) values(91,42,5,0,?,?)", day.minusDays(2), day.plusDays(2));
        db.update("insert into contract values(101,91,42,1,?,?,'测试联系1')", day.minusDays(2), day.plusDays(2));
        db.update("insert into family_watch_link values(88,1,91)");
        member(1);
    }

    int compete(int threads, Callable<Integer> request) throws Exception
    {
        var pool = Executors.newFixedThreadPool(threads);
        var start = new CyclicBarrier(threads);
        try
        {
            var tasks = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (long id = 1; id <= threads; id++)
            {
                long actor = id;
                tasks.add(pool.submit(() -> {
                    member(actor);
                    try
                    {
                        start.await(5, TimeUnit.SECONDS);
                        return request.call();
                    }
                    finally
                    {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            int successes = 0;
            for (var task : tasks) successes += task.get(12, TimeUnit.SECONDS);
            return successes;
        }
        finally
        {
            pool.shutdownNow();
        }
    }
}
