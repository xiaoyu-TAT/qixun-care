package com.zzyl.nursing.iot;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 家属申请关联在住老人时提交的身份核验信息和家属关系。
 *
 * @author zzyl
 */
@Getter
@Setter
public class FamilyBinding
{
    @NotBlank(message = "请填写老人姓名。")
    @Size(max = 50, message = "请核对老人姓名。")
    private String name;
    @NotBlank(message = "请填写老人证件号。")
    @Size(min = 18, max = 18, message = "请核对老人证件号。")
    private String idCard;
    @NotBlank(message = "请填写家属关系。")
    @Size(max = 32, message = "家属关系不能超过 32 个字符。")
    private String remark;
}
