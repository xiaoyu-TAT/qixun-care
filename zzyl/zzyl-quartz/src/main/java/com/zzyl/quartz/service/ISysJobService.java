package com.zzyl.quartz.service;

import java.util.List;
import org.quartz.SchedulerException;
import com.zzyl.common.exception.job.TaskException;
import com.zzyl.quartz.domain.SysJob;

/**
 * 定时任务调度信息信息 服务层
 * 
 * @author ruoyi
 */
public interface ISysJobService
{
    /**
     * 获取quartz调度器的计划任务
     * 
     * @param job 调度信息
     * @return 调度任务集合
     */
    public List<SysJob> selectJobList(SysJob job);

    /**
     * 通过调度任务ID查询调度信息
     * 
     * @param jobId 调度任务ID
     * @return 调度任务对象信息
     */
    public SysJob selectJobById(Long jobId);

    /**
     * 暂停任务
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器暂停任务失败
     */
    public int pauseJob(SysJob job) throws SchedulerException;

    /**
     * 恢复任务
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器恢复任务失败
     */
    public int resumeJob(SysJob job) throws SchedulerException;

    /**
     * 删除任务后，所对应的trigger也将被删除
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器移除任务或关联触发器失败
     */
    public int deleteJob(SysJob job) throws SchedulerException;

    /**
     * 批量删除调度信息
     * 
     * @param jobIds 需要删除的任务ID
     * @throws SchedulerException 调度器删除批次中的任务失败
     */
    public void deleteJobByIds(Long[] jobIds) throws SchedulerException;

    /**
     * 任务调度状态修改
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器无法按目标状态暂停或恢复任务
     */
    public int changeStatus(SysJob job) throws SchedulerException;

    /**
     * 立即运行任务
     * 
     * @param job 调度信息
     * @return 调度器中存在该任务并已发出触发请求时返回 true，否则返回 false
     * @throws SchedulerException 调度器检查任务是否存在或触发任务失败
     */
    public boolean run(SysJob job) throws SchedulerException;

    /**
     * 新增任务
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器注册新任务或设置初始暂停状态失败
     * @throws TaskException 指定的错过触发时间处理策略不适用于 Cron 任务
     */
    public int insertJob(SysJob job) throws SchedulerException, TaskException;

    /**
     * 更新任务
     * 
     * @param job 调度信息
     * @return 受影响的任务记录数
     * @throws SchedulerException 调度器移除旧任务或按新配置重新调度失败
     * @throws TaskException 指定的错过触发时间处理策略不适用于 Cron 任务
     */
    public int updateJob(SysJob job) throws SchedulerException, TaskException;

    /**
     * 校验cron表达式是否有效
     * 
     * @param cronExpression 表达式
     * @return 结果
     */
    public boolean checkCronExpressionIsValid(String cronExpression);
}
