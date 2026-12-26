package com.zzyl.nursing.care;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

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
}
