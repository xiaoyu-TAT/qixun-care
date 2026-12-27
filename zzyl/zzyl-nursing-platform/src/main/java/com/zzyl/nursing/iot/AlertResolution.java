package com.zzyl.nursing.iot;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 员工办结报警时提交的处理结果。
 *
 * @author zzyl
 */
@Getter
@Setter
public class AlertResolution
{
    @NotBlank(message = "请填写报警处理结果。")
    @Size(max = 500, message = "处理结果不能超过 500 个字符。")
    private String processingResult;
}
