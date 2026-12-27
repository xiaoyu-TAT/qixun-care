package com.zzyl.common.enums;

import java.util.HashMap;
import java.util.Map;
import org.springframework.lang.Nullable;

/**
 * 请求方式
 *
 * @author ruoyi
 */
public enum HttpMethod
{
    /** 获取资源内容 */
    GET,
    /** 仅获取响应头 */
    HEAD,
    /** 提交数据供服务端处理 */
    POST,
    /** 创建或整体替换指定资源 */
    PUT,
    /** 局部更新资源 */
    PATCH,
    /** 删除指定资源 */
    DELETE,
    /** 查询支持的请求方法等通信选项 */
    OPTIONS,
    /** 回显请求以诊断传输路径 */
    TRACE;

    private static final Map<String, HttpMethod> MAPPINGS = new HashMap<>(16);

    static
    {
        for (HttpMethod httpMethod : values())
        {
            MAPPINGS.put(httpMethod.name(), httpMethod);
        }
    }

    @Nullable
    public static HttpMethod resolve(@Nullable String method)
    {
        return (method != null ? MAPPINGS.get(method) : null);
    }

    public boolean matches(String method)
    {
        return (this == resolve(method));
    }
}
