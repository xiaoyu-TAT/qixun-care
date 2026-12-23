package com.zzyl.nursing.mapper;

import com.zzyl.nursing.domain.FamilyMember;
import org.apache.ibatis.annotations.Param;

/**
 * 小程序家属与预约统计。
 *
 * @author zzyl
 */
public interface FamilyMemberMapper
{
    /**
     * 按 OpenID 登记家属，老用户只更新已验证的手机号。
     * @param openId 微信用户标识
     * @param phone 微信验证的手机号
     * @param name 首次登录生成的昵称
     * @return 数据库报告的受影响行数
     */
    int saveOrUpdate(@Param("openId") String openId, @Param("phone") String phone, @Param("name") String name);

    /**
     * 查询签发令牌需要的会员标识和昵称。
     * @param openId 微信用户标识
     * @return 已注册家属
     */
    FamilyMember findByOpenId(@Param("openId") String openId);

    /**
     * 按数据库时区查询当前会员当天的取消次数。
     * @param memberId 登录会员标识
     * @return 当天取消次数
     */
    int cancelledToday(@Param("memberId") Long memberId);
}
