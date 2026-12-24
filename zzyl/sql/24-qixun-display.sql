-- 只修订初始资料的显示文字。保留机构自定义数据、账号权限和任务调度配置。
SET NAMES utf8mb4;
START TRANSACTION;

UPDATE sys_dept SET dept_name = '栖巡照护'
WHERE dept_id = 100 AND parent_id = 0 AND ancestors = '0'
  AND dept_name = '中州养老' AND del_flag = '0';

UPDATE sys_dept d JOIN (
    SELECT 101 AS id, 100 AS parent, '深圳总公司' AS old_name, '北京院区' AS new_name
    UNION ALL SELECT 102, 100, '长沙分公司', '社区养老中心'
    UNION ALL SELECT 103, 101, '研发部门', '综合办公室'
    UNION ALL SELECT 104, 101, '市场部门', '接待与入住服务部'
    UNION ALL SELECT 105, 101, '测试部门', '护理部'
    UNION ALL SELECT 106, 101, '财务部门', '财务结算室'
    UNION ALL SELECT 107, 101, '运维部门', '设施保障部'
    UNION ALL SELECT 108, 102, '市场部门', '居家服务组'
    UNION ALL SELECT 109, 102, '财务部门', '社区综合服务组'
) m ON d.dept_id = m.id AND d.parent_id = m.parent AND d.dept_name = m.old_name
SET d.dept_name = m.new_name
WHERE d.del_flag = '0' AND d.update_time IS NULL AND d.create_by = 'admin';

UPDATE sys_post p JOIN (
    SELECT 1 AS id, 'ceo' AS code, '董事长' AS old_name, '院长' AS new_name
    UNION ALL SELECT 2, 'se', '项目经理', '护理主管'
    UNION ALL SELECT 3, 'hr', '人力资源', '人事专员'
    UNION ALL SELECT 4, 'user', '普通员工', '护理员'
) m ON p.post_id = m.id AND p.post_code = m.code AND p.post_name = m.old_name
SET p.post_name = m.new_name
WHERE p.update_time IS NULL AND p.create_by = 'admin';

-- 不修改框架提供的登录名、密码或联系方式。
UPDATE sys_user SET nick_name = '护理主管', remark = '院区护理部'
WHERE user_id = 2 AND dept_id = 105 AND user_name = 'ry' AND nick_name = '若依'
  AND remark = '测试员' AND del_flag = '0' AND update_time IS NULL;

UPDATE sys_notice SET notice_title = '家属来院探访须知',
    notice_content = '接待时间为每日 08:00 至 18:00。家属到院后请先在一层接待处登记，午休时段请保持安静。'
WHERE notice_id = 1 AND notice_title = '温馨提醒：2018-07-01 若依新版本发布啦'
  AND notice_content = '新版本内容' AND update_time IS NULL;

UPDATE sys_notice SET notice_title = '交接班时请核对床位设备状态',
    notice_content = '交班前请核对本楼层的在住床位、设备最近上报时间和待处理报警，在交班记录中注明需跟进的事项。'
WHERE notice_id = 2 AND notice_title = '维护通知：2018-07-01 若依系统凌晨维护'
  AND notice_content = '维护内容' AND update_time IS NULL;

UPDATE sys_job SET job_name = '护理调度心跳', remark = '每五秒记录一次调度心跳，默认暂停'
WHERE job_group = 'DEFAULT' AND invoke_target = 'helloTask.myTask' AND cron_expression = '0/5 * * * * ?'
  AND job_name = '护理调度演示' AND remark = '每五秒输出一次演示日志，默认暂停';

COMMIT;
