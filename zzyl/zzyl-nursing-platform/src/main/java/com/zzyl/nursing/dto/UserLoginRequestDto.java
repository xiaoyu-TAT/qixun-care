package com.zzyl.nursing.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 两个临时码分别来自 wx.login 和手机号授权，昵称不参与身份判断。
 *
 * @author zzyl
 */
public class UserLoginRequestDto
{
    @NotBlank(message = "缺少微信登录凭证")
    @Size(max = 512, message = "微信登录凭证过长")
    private String code;

    @NotBlank(message = "请授权获取手机号")
    @Size(max = 512, message = "手机号授权凭证过长")
    private String phoneCode;

    @Size(max = 64, message = "昵称过长")
    private String nickName;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getPhoneCode() { return phoneCode; }
    public void setPhoneCode(String phoneCode) { this.phoneCode = phoneCode; }
    public String getNickName() { return nickName; }
    public void setNickName(String nickName) { this.nickName = nickName; }
}
