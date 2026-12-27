package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 护理服务核价、订单提交和服务评价的请求参数。
 *
 * @author zzyl
 */
@Getter
@Setter
public class OrderForm
{
    @NotNull(message = "请选择家人。")
    private Long linkId;
    @NotNull(message = "请选择家人。")
    private Long elderId;
    @NotNull(message = "请选择护理项目。")
    private Long projectId;
    @NotNull(message = "请选择期望服务时间。")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime serviceTime;

    @Getter
    @Setter
    public static class Review
    {
        @NotNull(message = "请为本次服务评分。")
        @Digits(integer = 1, fraction = 0, message = "请选择 1 至 5 分的整数评分。")
        @Min(value = 1, message = "请选择 1 至 5 分的整数评分。")
        @Max(value = 5, message = "请选择 1 至 5 分的整数评分。")
        private BigDecimal rating;
        @Size(max = 200, message = "评价不能超过 200 个字符。")
        private String reviewNote;
    }

    /** 以服务端复查结果计价，客户确认值只用于发现变价。 */
    @Getter
    @Setter
    public static class Submit extends OrderForm
    {
        @NotNull(message = "请返回服务详情，重新确认订单。")
        @Pattern(regexp = "[a-zA-Z0-9_-]{16,64}", message = "请返回服务详情，重新确认订单。")
        private String requestId;

        @NotNull(message = "请重新确认服务费用。")
        @Digits(integer = 8, fraction = 2, message = "请重新确认服务费用。")
        @DecimalMin(value = "0", message = "请重新确认服务费用。")
        private BigDecimal expectedAmount;
        @NotBlank(message = "请重新确认项目名称。")
        @Size(max = 100, message = "请重新确认项目名称。")
        private String expectedName;
        @NotNull(message = "请重新确认计价单位。")
        @Size(max = 50, message = "请重新确认计价单位。")
        private String expectedUnit;
    }
}
