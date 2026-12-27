package com.zzyl.nursing.iot;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 为有报警或看板查看权限的登录用户签发一次性连接票据。
 *
 * @author zzyl
 */
@Api(tags = "智能监测 · 实时通知")
@RestController
@RequiredArgsConstructor
public class AlertTicketController extends BaseController
{
    private final AlertSocket socket;

    @ApiOperation("申请 30 秒内有效的一次性报警连接票据")
    @PreAuthorize("@ss.hasAnyPermi('nursing:alertData:list,elder:floor:smart')")
    @PostMapping("/alert-data/ticket")
    public AjaxResult ticket()
    {
        return success(Map.of("ticket", socket.issue(getLoginUser())));
    }
}
