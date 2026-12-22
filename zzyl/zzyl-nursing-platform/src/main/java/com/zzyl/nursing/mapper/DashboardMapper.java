package com.zzyl.nursing.mapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface DashboardMapper
{
    List<Map<String, Object>> floors();
    List<Map<String, Object>> admissions(LocalDate since);
    List<Map<String, Object>> levels();
    int activeProjects();
    int activePlans();
    int activeLevels();
}
