-- 依赖若依 sys_job 及 08 合同表。保留管理员已经调整过的调度规则与启停状态。
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy,
                     concurrent, status, create_by, create_time, remark)
SELECT j.title, 'DEFAULT', j.target, j.cron_rule, j.policy, '1', j.state, 'admin', NOW(), j.description
FROM (
    SELECT '定时更新合同状态' AS title, 'contractTask.updateContractStatusTask' AS target,
           '0 0 1 * * ?' AS cron_rule, '1' AS policy, '0' AS state,
           '每天凌晨一点启用有效期内的待生效合同' AS description
    UNION ALL SELECT '护理调度心跳', 'helloTask.myTask', '0/5 * * * * ?', '3', '1',
           '每五秒记录一次调度心跳，默认暂停'
) j
WHERE NOT EXISTS (
    SELECT 1 FROM sys_job s WHERE REPLACE(TRIM(s.invoke_target), '()', '') = j.target
);

COMMIT;
