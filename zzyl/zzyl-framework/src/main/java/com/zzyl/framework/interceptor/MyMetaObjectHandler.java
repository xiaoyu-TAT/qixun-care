package com.zzyl.framework.interceptor;

import java.util.Date;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.zzyl.common.utils.SecurityUtils;

/**
 * 在新增和修改记录时填充操作人及操作时间。
 *
 * @author zzyl
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler
{
    @Override
    public void insertFill(MetaObject metaObject)
    {
        fillAudit(metaObject, "createBy", "createTime");
    }

    @Override
    public void updateFill(MetaObject metaObject)
    {
        fillAudit(metaObject, "updateBy", "updateTime");
    }

    /** 表单可能带回旧的操作人和时间，写入时以当前登录人和服务端时间为准。 */
    private void fillAudit(MetaObject metaObject, String operator, String time)
    {
        if (metaObject.hasSetter(operator))
        {
            setFieldValByName(operator, SecurityUtils.getUserId().toString(), metaObject);
        }
        if (metaObject.hasSetter(time))
        {
            setFieldValByName(time, new Date(), metaObject);
        }
    }
}
