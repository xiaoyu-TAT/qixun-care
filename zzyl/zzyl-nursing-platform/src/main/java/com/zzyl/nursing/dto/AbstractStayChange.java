package com.zzyl.nursing.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.common.utils.file.AttachmentPaths;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 续签、换床和退住申请共用的入住版本号，用于识别过期表单。
 *
 * @author zzyl
 */
@Getter
@Setter
public abstract class AbstractStayChange
{
    @NotNull(message = "请刷新入住记录后重试。")
    @Min(value = 0, message = "请刷新入住记录后重试。")
    private Integer version;

    @Getter
    @Setter
    public static class Renew extends AbstractStayChange
    {
        @NotBlank(message = "请填写续签合同名称。")
        @Size(max = 100, message = "合同名称最多 100 个字。")
        private String contractName;
        @NotBlank(message = "请先上传续签合同。")
        @Pattern(regexp = AttachmentPaths.CONTRACT, message = "请使用合同目录中的附件。")
        private String agreementPath;
        @NotNull(message = "请选择签约时间。")
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime signDate;
        @NotNull(message = "请选择续签截止时间。")
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime endDate;
    }

    @Getter
    @Setter
    public static class Move extends AbstractStayChange
    {
        @NotNull(message = "请选择新床位。")
        private Long bedId;
        @NotNull(message = "请重新选择房间。")
        private Long roomId;
        @NotNull(message = "请核对新床位费。")
        @DecimalMin(value = "0", message = "请核对新床位费。")
        private BigDecimal bedFee;
    }

    @Getter
    @Setter
    public static class Checkout extends AbstractStayChange
    {
        public static final String CONFIRMATION_REQUIRED = "请核对未结事项并确认退住。";

        @AssertTrue(message = CONFIRMATION_REQUIRED)
        private boolean confirmed;
        @NotNull(message = "请重新核对待执行任务。")
        private List<String> taskVersions;
    }
}
