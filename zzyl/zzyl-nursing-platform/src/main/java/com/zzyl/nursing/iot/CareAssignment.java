package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CareAssignment
{
    private Long elderId;
    private String elderName;
    private String bedNumber;
    @NotNull(message = "请选择护理员或清空已选人员。")
    private List<@NotNull(message = "请选择有效的护理员。") @Positive(message = "请选择有效的护理员。") Long> nurseIds = new ArrayList<>();
}
