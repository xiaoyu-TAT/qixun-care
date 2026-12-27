package com.zzyl.nursing.care;

import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.task.CareTaskJob;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CareTaskJobTest
{
    @Test
    void isolatesFailuresAndKeepsAutomaticReportSeparateFromManualRun() throws Exception
    {
        CareFixture f = new CareFixture();
        CarePlanner.Result good = f.transaction(() -> new CarePlanner(f.mapper, 60).generate(100L, NOW));
        CareTaskMapper tasks = mock(CareTaskMapper.class);
        CarePlanner planner = mock(CarePlanner.class);
        CareTaskJob job = new CareTaskJob(tasks, planner);
        assertNull(job.latest());
        when(tasks.stays(any())).thenReturn(List.of(101L, 100L), List.of(), List.of());
        when(planner.generate(eq(101L), any())).thenThrow(new IllegalStateException("合成内部信息"));
        when(planner.generate(eq(100L), any())).thenReturn(good);
        job.run();
        var report = job.latest();
        assertNotNull(report.getScannedAt());
        assertEquals(2, report.getResult().getCreated());
        assertEquals(1, report.getResult().getFailed());
        assertEquals(Set.of(101L), report.getResult().getFailedStayIds());
        var skipped = report.getResult().getSkipped().iterator().next();
        assertEquals(11L, skipped.getPlanId());
        assertEquals(23L, skipped.getProjectId());
        assertTrue(skipped.getReason().contains("频次"));
        assertEquals(0, job.refresh().getFailed());
        assertSame(report, job.latest());
        job.run();
        assertEquals(0, job.latest().getResult().getFailed());
        assertEquals(Set.of(101L), job.latest().getLastFailure().getFailedStayIds());
    }

    @Test
    void scanFailureCannotLeaveAnOldSuccessInPlace()
    {
        CareTaskMapper tasks = mock(CareTaskMapper.class);
        CareTaskJob job = new CareTaskJob(tasks, mock(CarePlanner.class));
        when(tasks.stays(any())).thenReturn(List.of()).thenThrow(new IllegalStateException("合成内部信息"));
        job.run();
        assertNotNull(job.latest().getResult());
        assertThrows(IllegalStateException.class, job::run);
        assertNull(job.latest().getResult());
    }
}
