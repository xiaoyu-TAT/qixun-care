package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.insights.brief.BriefWindow;
import com.zzyl.nursing.insights.brief.CareBriefService;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareBriefTest
{
    private CareFixture f;
    private CareBriefService briefs;

    @BeforeEach
    void setUp() throws Exception
    {
        f = new CareFixture();
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(f.db.getDataSource());
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
            new ClassPathResource("mapper/nursing/CareBriefMapper.xml"));
        briefs = new CareBriefService(new SqlSessionTemplate(factory.getObject()).getMapper(CareBriefMapper.class));
        task(1, 7L, 0, NOW.minusHours(3), null);
        task(2, 7L, 1, NOW.minusHours(2), NOW.minusMinutes(20));
        task(3, 8L, 2, NOW.minusHours(1), NOW.minusMinutes(50));
        task(4, null, 0, NOW.plusHours(1), null);
        task(5, 8L, 1, NOW.minusDays(1), NOW.minusDays(1));
        task(6, 8L, 0, NOW.plusHours(6), null);
        task(7, 8L, 3, NOW.minusHours(3), null);
        task(8, 8L, 0, NOW.minusMinutes(30), null);
        f.db.update("update care_task set pending_to_id=7 where id=8");
    }

    private void task(int id, Long user, int status, LocalDateTime scheduled, LocalDateTime executed)
    {
        f.db.update("insert into care_task (id,check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
            + "scheduled_at,due_at,shift_no,assignee_id,status,executed_at,note)"
            + " values (?,100,3,11,'计划',?,'合成照护',?,?,1,?,?,?,'内部备注')",
            id, id, scheduled, scheduled.plusMinutes(30), user, status, executed);
    }

    @Test
    void handoverIncludesCarriedAndUpcomingTasksAndStopsAtNextShift()
    {
        var result = briefs.read(new BriefWindow("shift", 100L, NOW), 1L, true);
        var counts = result.getCounts();
        assertEquals(3, counts.getWaiting());
        assertEquals(2, counts.getOverdue());
        assertEquals(1, counts.getCarried());
        assertEquals(1, counts.getUpcoming());
        assertEquals(1, counts.getUnassigned());
        assertEquals(1, counts.getTransferring());
        assertEquals(2, counts.getDone());
        assertEquals(1, counts.getAbnormal());
        assertEquals(1, counts.getLate());
        assertEquals(5, result.getSources().size());
        assertEquals(1L, result.getSources().get(0).getId());
        assertEquals(8L, result.getSources().get(1).getId());
        assertEquals(4, briefs.read(new BriefWindow("today", null, NOW), 1L, true).getCounts().getWaiting());
    }

    @Test
    void recordsUseExecutionTimeAndRecheckTheResponsibleNurseAndStay()
    {
        var window = new BriefWindow("week", null, NOW);
        var report = briefs.read(window, 8L, false);
        assertEquals(2, report.getCounts().getDone());
        assertEquals(0, report.getCounts().getWaiting());
        assertEquals(List.of(3L,5L), report.getSources().stream().map(s -> s.getId()).collect(Collectors.toList()));
        var shift = new BriefWindow("shift", null, NOW);
        assertEquals(3, briefs.read(shift, 7L, false).getSources().size());
        f.db.update("update care_task set pending_to_id=null where id=8");
        assertEquals(2, briefs.read(shift, 7L, false).getSources().size());
        f.db.update("update sys_user set status=1 where user_id=7");
        assertTrue(briefs.read(shift, 7L, false).getResidents().isEmpty());
        assertEquals(403, assertThrows(ServiceException.class,
            () -> briefs.read(new BriefWindow("week",100L,NOW),7L,false)).getCode());
        f.db.update("update check_in set status=1");
        assertTrue(briefs.read(shift, 1L, true).getSources().isEmpty());
    }

    @Test
    void narrowerPeriodKeepsTheAuthorizedStayWithoutFallingBackToEveryone()
    {
        f.db.update("update care_task set status=3 where id not in (2,5)");
        f.db.update("update care_task set executed_at=? where id=5",NOW.minusHours(3));
        var today = briefs.read(new BriefWindow("today", 100L, NOW), 8L, false);
        assertEquals(1, today.getCounts().getDone());
        var current = briefs.read(new BriefWindow("shift", 100L, NOW), 8L, false);
        assertEquals(1, current.getResidents().size());
        assertEquals(0, current.getCounts().getDone());
        assertTrue(current.getSources().isEmpty());
        var later = NOW.plusDays(9);
        var week = briefs.read(new BriefWindow("week", 100L, later), 8L, false);
        assertTrue(week.getSources().isEmpty());
        assertEquals(1, briefs.read(new BriefWindow("month", 100L, later), 8L, false).getCounts().getDone());
        f.db.update("update care_task set assignee_id=7 where id=5");
        assertThrows(ServiceException.class, () -> briefs.read(new BriefWindow("week",100L,later), 8L, false));
    }

    @Test
    void evidenceLimitDoesNotLimitTotalsOrIncludeFutureExecutions()
    {
        for (int i=10; i<50; i++) task(i, 7L, 1, NOW.minusDays(1), NOW);
        task(50, 7L, 2, NOW, NOW.plusSeconds(1));
        var report = briefs.read(new BriefWindow("month", null, NOW), 1L, true);
        assertEquals(43, report.getCounts().getDone());
        assertEquals(30, report.getSources().size());
        assertEquals(1, report.getCounts().getAbnormal());
        f.db.update("update contract set status=0");
        assertTrue(briefs.read(new BriefWindow("week",null,NOW), 1L, true).getSources().isEmpty());
        assertThrows(ServiceException.class, () -> new BriefWindow("year", null, NOW));
        assertThrows(ServiceException.class, () -> new BriefWindow("today", -1L, NOW));
    }
}
