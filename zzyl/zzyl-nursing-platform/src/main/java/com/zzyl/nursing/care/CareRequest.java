package com.zzyl.nursing.care;

import com.zzyl.common.xss.Xss;
import javax.validation.constraints.Size;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * 护理任务变更请求，使用任务版本校验分配、交班和执行操作。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CareRequest
{
    @NotNull(message = "请刷新列表后重新选择护理任务。")
    @Min(value = 0, message = "请刷新列表后重新选择护理任务。")
    private Integer version;

    @Getter
    @Setter
    public static class Target extends CareRequest
    {
        @NotNull(message = "请选择负责护理员。")
        @Positive(message = "请重新选择负责护理员。")
        private Long userId;
    }

    @Getter
    @Setter
    public static class Assignment extends Target
    {
        private boolean saveDuty;
    }

    @Getter
    @Setter
    public static class Execution extends CareRequest
    {
        @NotNull(message = "请选择正常完成或执行异常。")
        private Boolean abnormal;

        @Size(max = 500, message = "请将护理备注缩短到 500 个字以内。")
        @Xss(message = "请使用纯文本填写护理备注。")
        private String note;
    }
}
