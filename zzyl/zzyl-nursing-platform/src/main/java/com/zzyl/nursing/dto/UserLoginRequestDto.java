package com.zzyl.nursing.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 微信登录仅接收 wx.login 返回的临时凭证。
 *
 * @author zzyl
 */
public class UserLoginRequestDto
{
    @NotBlank(message = "缺少微信登录凭证")
    @Size(max = 512, message = "微信登录凭证过长")
    private String code;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
}
