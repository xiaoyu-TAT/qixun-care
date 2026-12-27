package com.zzyl.system.service.impl;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.zzyl.common.constant.Constants;
import com.zzyl.system.domain.SysLogininfor;
import com.zzyl.system.mapper.SysLogininforMapper;
import com.zzyl.system.service.ISysLogininforService;

/**
 * 系统访问日志情况信息 服务层处理
 * 
 * @author ruoyi
 */
@Service
public class SysLogininforServiceImpl implements ISysLogininforService
{

    /** 旧版本会把认证组件的异常原文当作失败原因保存，只展示已知的本地提示。 */
    private static final Set<String> LOGIN_FAILURES = Set.of(
        "* 必须填写", "验证码错误", "验证码已失效", "用户不存在/密码错误", "对不起，您的账号已被删除",
        "用户已封禁，请联系管理员", "很遗憾，访问IP已被列入系统黑名单", "服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    /** 中文消息模板对较大的次数或分钟数会加千位分隔符。 */
    private static final String COUNT = "(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)";
    private static final Pattern LOCKED = Pattern.compile("密码输入错误" + COUNT + "次，帐户锁定" + COUNT + "分钟");

    @Autowired
    private SysLogininforMapper logininforMapper;

    /**
     * 新增系统登录日志
     * 
     * @param logininfor 访问日志对象
     */
    @Override
    public void insertLogininfor(SysLogininfor logininfor)
    {
        logininforMapper.insertLogininfor(logininfor);
    }

    /**
     * 查询系统登录日志集合
     * 
     * @param logininfor 访问日志对象
     * @return 登录记录集合
     */
    @Override
    public List<SysLogininfor> selectLogininforList(SysLogininfor logininfor)
    {
        List<SysLogininfor> rows = logininforMapper.selectLogininforList(logininfor);
        for (SysLogininfor row : rows)
        {
            String message = row.getMsg();
            if (Constants.FAIL.equals(row.getStatus()) && message != null
                    && !LOGIN_FAILURES.contains(message) && !LOCKED.matcher(message).matches())
            {
                row.setMsg("登录失败，请联系管理员核对登录记录。");
            }
        }
        return rows;
    }

    /**
     * 批量删除系统登录日志
     * 
     * @param infoIds 需要删除的登录日志ID
     * @return 结果
     */
    @Override
    public int deleteLogininforByIds(Long[] infoIds)
    {
        return logininforMapper.deleteLogininforByIds(infoIds);
    }

    /**
     * 清空系统登录日志
     */
    @Override
    public void cleanLogininfor()
    {
        logininforMapper.cleanLogininfor();
    }
}
