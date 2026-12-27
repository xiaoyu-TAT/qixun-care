package com.zzyl.system.service.impl;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.zzyl.system.domain.SysOperLog;
import com.zzyl.system.mapper.SysOperLogMapper;
import com.zzyl.system.service.ISysOperLogService;

/**
 * 操作日志 服务层处理
 * 
 * @author ruoyi
 */
@Service
public class SysOperLogServiceImpl implements ISysOperLogService
{
    @Autowired
    private SysOperLogMapper operLogMapper;

    /**
     * 新增操作日志
     * 
     * @param operLog 操作日志对象
     */
    @Override
    public void insertOperlog(SysOperLog operLog)
    {
        operLogMapper.insertOperlog(operLog);
    }

    /**
     * 查询系统操作日志集合
     * 
     * @param operLog 操作日志对象
     * @return 操作日志集合
     */
    @Override
    public List<SysOperLog> selectOperLogList(SysOperLog operLog)
    {
        List<SysOperLog> rows = operLogMapper.selectOperLogList(operLog);
        rows.forEach(this::hideException);
        return rows;
    }

    /**
     * 批量删除系统操作日志
     * 
     * @param operIds 需要删除的操作日志ID
     * @return 结果
     */
    @Override
    public int deleteOperLogByIds(Long[] operIds)
    {
        return operLogMapper.deleteOperLogByIds(operIds);
    }

    /**
     * 查询操作日志详细
     * 
     * @param operId 操作ID
     * @return 操作日志对象
     */
    @Override
    public SysOperLog selectOperLogById(Long operId)
    {
        SysOperLog row = operLogMapper.selectOperLogById(operId);
        hideException(row);
        return row;
    }

    /** 历史记录可能含有异常原文。列表、详情与导出统一在读取时处理。 */
    private void hideException(SysOperLog row)
    {
        if (row != null && row.getErrorMsg() != null && !row.getErrorMsg().isBlank())
        {
            row.setErrorMsg("操作失败，请联系管理员核对操作记录。");
        }
    }

    /**
     * 清空操作日志
     */
    @Override
    public void cleanOperLog()
    {
        operLogMapper.cleanOperLog();
    }
}
