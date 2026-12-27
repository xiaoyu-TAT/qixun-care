package com.zzyl.common.exception.job;

/**
 * 计划策略异常
 * 
 * @author ruoyi
 */
public class TaskException extends Exception
{
    private static final long serialVersionUID = 1L;

    private Code code;

    public TaskException(String msg, Code code)
    {
        this(msg, code, null);
    }

    public TaskException(String msg, Code code, Exception nestedEx)
    {
        super(msg, nestedEx);
        this.code = code;
    }

    public Code getCode()
    {
        return code;
    }

    public enum Code
    {
        /** 创建的任务已存在 */
        TASK_EXISTS,
        /** 指定任务不存在 */
        NO_TASK_EXISTS,
        /** 任务已启动，不能重复启动 */
        TASK_ALREADY_STARTED,
        /** 未能确定任务异常的原因 */
        UNKNOWN,
        /** 任务配置错误 */
        CONFIG_ERROR,
        /** 执行任务的节点不可用 */
        TASK_NODE_NOT_AVAILABLE
    }
}