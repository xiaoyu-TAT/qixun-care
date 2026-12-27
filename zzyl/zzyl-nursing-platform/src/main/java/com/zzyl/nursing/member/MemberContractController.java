package com.zzyl.nursing.member;

import com.github.pagehelper.PageInfo;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.iot.MemberHealthService;
import com.zzyl.nursing.vo.MemberContractVo;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 家属按本人的有效入住绑定查询合同摘要。
 *
 * @author zzyl
 */
@Api(tags = "小程序 · 我的合同")
@RestController
@RequestMapping(value = "/member/contract", produces = "application/json")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class MemberContractController
{
    private final MemberHealthService family;

    @ApiOperation("分页查看本人已绑定家人当前生效的入住合同")
    @GetMapping("/list")
    public AjaxResult list(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                           @Validated BookingPage query,
                           @ApiParam(hidden = true) @RequestParam(value = "page", required = false) String legacyPage)
    {
        // 旧版额外传 page，且依赖合同摘要不再提供的家人详情。
        if (legacyPage != null)
        {
            return AjaxResult.error(HttpStatus.BAD_REQUEST, "请更新栖巡家属端小程序后再查看合同。");
        }
        PageInfo<MemberContractVo> page = new PageInfo<>(family.contracts(member, query));
        return AjaxResult.success(Map.of("records", page.getList(), "total", page.getTotal(), "pages", page.getPages()));
    }
}
