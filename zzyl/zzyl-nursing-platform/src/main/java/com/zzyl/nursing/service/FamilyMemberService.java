package com.zzyl.nursing.service;

import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.FamilyMember;
import com.zzyl.nursing.dto.UserLoginRequestDto;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.vo.LoginVo;
import com.zzyl.nursing.wechat.WechatService;

/**
 * 以微信身份登录家属小程序，按需绑定手机号。
 *
 * @author zzyl
 */
@Service
public class FamilyMemberService
{
    private static final String[] PREFIXES = { "春风", "暖阳", "晴空", "云朵", "绿荫", "秋月" };
    private final WechatService wechat;
    private final FamilyMemberMapper members;
    private final MemberTokenService tokens;

    public FamilyMemberService(WechatService wechat, FamilyMemberMapper members, MemberTokenService tokens)
    {
        this.wechat = wechat;
        this.members = members;
        this.tokens = tokens;
    }

    public LoginVo login(UserLoginRequestDto request)
    {
        String openId = wechat.getOpenId(request.getCode());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String name = PREFIXES[random.nextInt(PREFIXES.length)] + random.nextInt(1000, 10000);
        members.registerIfAbsent(openId, name);
        FamilyMember member = members.findByOpenId(openId);
        return new LoginVo(tokens.issue(member), member.getName());
    }

    public boolean hasPhone(Long memberId)
    {
        return members.hasPhone(memberId);
    }

    public void bindPhone(Long memberId, String phoneCode)
    {
        String openId = members.findOpenId(memberId);
        if (openId == null || openId.isBlank())
        {
            throw new ServiceException("登录状态已失效，请重新登录。", 401);
        }
        String phone = wechat.getPhone(phoneCode, openId);
        if (members.updatePhone(memberId, phone) == 0)
        {
            throw new ServiceException("手机号绑定失败，请重新登录后再试。");
        }
    }

    public int cancelledToday(Long memberId)
    {
        return members.cancelledToday(memberId);
    }
}
