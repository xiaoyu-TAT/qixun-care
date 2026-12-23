package com.zzyl.nursing.vo;

/**
 * 小程序登录成功后返回的会话信息。
 *
 * @author zzyl
 */
public class LoginVo
{
    private final String token;
    private final String nickName;

    public LoginVo(String token, String nickName)
    {
        this.token = token;
        this.nickName = nickName;
    }

    public String getToken() { return token; }
    public String getNickName() { return nickName; }
}
