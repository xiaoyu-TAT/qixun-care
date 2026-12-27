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
     * 按 OpenID 登记新家属，已有会员保留昵称和手机号。
     * @param openId 微信用户标识
     * @param name 首次登录生成的昵称
     * @return 数据库报告的受影响行数
     */
    int registerIfAbsent(@Param("openId") String openId, @Param("name") String name);

    /**
     * 查询签发令牌需要的会员标识和昵称。
     * @param openId 微信用户标识
     * @return 已注册家属
     */
    FamilyMember findByOpenId(@Param("openId") String openId);

    /**
     * 绑定手机号时，从会员记录获取已验证的微信身份。
     *
     * @param memberId 登录会员编号
     * @return 会员对应的微信 OpenID，会员不存在时返回 {@code null}
     */
    String findOpenId(@Param("memberId") Long memberId);

    /**
     * 仅返回是否绑定，避免向页面暴露手机号。
     *
     * @param memberId 登录会员编号
     * @return 该会员是否已有非空手机号
     */
    boolean hasPhone(@Param("memberId") Long memberId);

    /**
     * 为当前会员保存微信验证的手机号。
     *
     * @param memberId 登录会员编号
     * @param phone 通过微信验证的手机号
     * @return 数据库报告的受影响会员记录数
     */
    int updatePhone(@Param("memberId") Long memberId, @Param("phone") String phone);

    /**
     * 按数据库时区查询当前会员当天的取消次数。
     * @param memberId 登录会员标识
     * @return 当天取消次数
     */
    int cancelledToday(@Param("memberId") Long memberId);
}
