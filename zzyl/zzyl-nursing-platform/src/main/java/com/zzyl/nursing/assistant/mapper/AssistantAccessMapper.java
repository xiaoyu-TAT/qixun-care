package com.zzyl.nursing.assistant.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 核验助手查询所需的在用账号、角色和菜单权限。
 *
 * @author zzyl
 */
public interface AssistantAccessMapper
{
    /**
     * 工作流回调没有浏览器登录态，按当前在用账号和角色重新核对两项权限。
     *
     * @param userId 待核验的员工编号
     * @param permission 本次工具调用需要的助手或业务权限标识
     * @return 账号在用且为管理员，或在用账号同时具备助手对话权限和指定权限时返回真
     */
    @Select("SELECT EXISTS (SELECT 1 FROM sys_user u "
        + "WHERE u.user_id = #{userId} AND u.status = '0' AND u.del_flag = '0' "
        + "AND (u.user_id = 1 OR (SELECT COUNT(DISTINCT m.perms) FROM sys_user_role ur "
        + "JOIN sys_role r ON r.role_id = ur.role_id AND r.status = '0' AND r.del_flag = '0' "
        + "JOIN sys_role_menu rm ON rm.role_id = r.role_id "
        + "JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.status = '0' "
        + "WHERE ur.user_id = u.user_id AND m.perms IN ('nursing:assistant:chat', #{permission})) = 2))")
    boolean allowed(@Param("userId") long userId, @Param("permission") String permission);
}
