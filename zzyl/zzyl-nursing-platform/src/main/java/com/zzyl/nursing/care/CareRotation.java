package com.zzyl.nursing.care;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.Value;

/**
 * 护理周排班的版本和各原岗的每日值班安排。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CareRotation
{
    @NotBlank(message = "缺少排班版本，请刷新周排班。")
    private String revision;

    @Valid
    @NotNull(message = "缺少排班明细，请刷新周排班。")
    private List<@NotNull(message = "请补全或移除空白排班行。") Row> rows;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Row
    {
        @NotNull(message = "请选择原岗班次。")
        @Min(value = 0, message = "请重新选择原岗班次。")
        @Max(value = 2, message = "请重新选择原岗班次。")
        @JsonDeserialize(using = WholeNumber.class)
        private Long shiftNo;

        @NotNull(message = "请选择原岗负责人。")
        @Positive(message = "请重新选择原岗负责人。")
        @JsonDeserialize(using = WholeNumber.class)
        private Long baseUserId;

        @NotNull(message = "请排满周一至周日的值班人员。")
        @Size(min = 7, max = 7, message = "请为每个原岗安排完整的七天班次。")
        @JsonDeserialize(contentUsing = WholeNumber.class)
        private List<@NotNull(message = "请补全每天的值班人员。") @Positive(message = "请重新选择值班人员。") Long> days;
    }

    /**
     * 班次和人员编号只接受 JSON 整数，避免小数被截断后排错班次或人员。
     */
    public static class WholeNumber extends JsonDeserializer<Long>
    {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException
        {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
            {
                throw JsonMappingException.from(parser, "班次和人员编号应为整数。");
            }
            return parser.getLongValue();
        }
    }

    @Value
    public static class Staff
    {
        Long id;
        String name;
    }

    @Value
    public static class View
    {
        String revision;
        List<Staff> staff;
        List<Row> rows;
    }
}
