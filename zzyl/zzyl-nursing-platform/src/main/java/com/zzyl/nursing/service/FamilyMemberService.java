package com.zzyl.nursing.service;

import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import com.zzyl.nursing.domain.FamilyMember;
import com.zzyl.nursing.dto.UserLoginRequestDto;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.vo.LoginVo;
import com.zzyl.nursing.wechat.WechatService;

/**
 * 以微信身份创建或更新家属，并签发小程序令牌。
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
        String phone = wechat.getPhone(request.getPhoneCode(), openId);
        String prefix = PREFIXES[ThreadLocalRandom.current().nextInt(PREFIXES.length)];
        members.saveOrUpdate(openId, phone, prefix + phone.substring(phone.length() - 4));
        FamilyMember member = members.findByOpenId(openId);
        return new LoginVo(tokens.issue(member), member.getName());
    }

    public int cancelledToday(Long memberId)
    {
        return members.cancelledToday(memberId);
    }
}
