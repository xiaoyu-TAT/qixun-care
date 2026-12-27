package com.zzyl.nursing.booking;

import com.github.pagehelper.PageInfo;
import com.zzyl.common.core.domain.AjaxResult;
import java.util.List;
import java.util.Map;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

/**
 * 校验分页参数，在家属端响应的 data 字段中返回记录和总数。
 *
 * @author zzyl
 */
@Getter
@Setter
public class BookingPage
{
    @Min(value = 1, message = "请从第 1 页开始查询。")
    @Max(value = 1000000, message = "请缩小查询范围。")
    private int pageNum = 1;
    @Min(value = 1, message = "每页至少显示 1 条。")
    @Max(value = 100, message = "每页最多显示 100 条。")
    private int pageSize = 10;

    public static <T> AjaxResult memberResult(List<T> rows)
    {
        return AjaxResult.success(Map.of("rows", rows, "total", new PageInfo<>(rows).getTotal()));
    }
}
