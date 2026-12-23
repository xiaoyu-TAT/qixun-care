package com.zzyl.nursing.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 微信手机号授权凭证，会员身份由服务端获取。
 *
 * @author zzyl
 */
public class BindPhoneRequestDto
{
    @NotBlank(message = "请授权获取手机号")
    @Size(max = 512, message = "手机号授权凭证过长")
    private String phoneCode;

    public String getPhoneCode() { return phoneCode; }
    public void setPhoneCode(String phoneCode) { this.phoneCode = phoneCode; }
}
