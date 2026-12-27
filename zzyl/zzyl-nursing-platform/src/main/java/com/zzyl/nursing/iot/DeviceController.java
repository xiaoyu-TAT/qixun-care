package com.zzyl.nursing.iot;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端的产品同步、设备注册与绑定、门禁控制接口。
 *
 * @author zzyl
 */
@Api(tags = "智能监测 · 设备管理")
@RestController
@RequestMapping("/nursing/device")
@RequiredArgsConstructor
public class DeviceController extends BaseController
{
    private final ProductCatalog catalog;
    private final DeviceService service;

    @ApiOperation("从 IoTDA 同步产品目录")
    @PreAuthorize("@ss.hasPermi('nursing:device:sync')")
    @Log(title = "同步产品", businessType = BusinessType.UPDATE, isSaveResponseData = false)
    @PostMapping("/syncProductList")
    public AjaxResult sync()
    {
        return success(catalog.sync());
    }

    @ApiOperation("获取已同步的产品")
    @PreAuthorize("@ss.hasAnyPermi('nursing:device:list,nursing:device:add,nursing:device:edit,nursing:device:query,nursing:alertRule:list,nursing:alertRule:add,nursing:alertRule:edit')")
    @GetMapping("/allProduct")
    public AjaxResult products()
    {
        return success(catalog.list());
    }

    @ApiOperation("读取产品服务及其属性")
    @PreAuthorize("@ss.hasAnyPermi('nursing:device:query,nursing:alertRule:add,nursing:alertRule:edit')")
    @GetMapping("/queryProduct/{productKey}")
    public AjaxResult model(@PathVariable String productKey)
    {
        return success(service.model(productKey));
    }

    @ApiOperation("分页查询设备")
    @PreAuthorize("@ss.hasPermi('nursing:device:list')")
    @GetMapping("/list")
    public TableDataInfo list(String deviceName, String productKey, Integer locationType)
    {
        startPage();
        return getDataTable(service.list(deviceName, productKey, locationType));
    }

    @ApiOperation("查询可绑定的在住老人、楼层、房间或床位")
    @PreAuthorize("@ss.hasAnyPermi('nursing:device:add,nursing:device:edit')")
    @GetMapping("/bindings")
    public AjaxResult bindings(@RequestParam int type)
    {
        return success(service.bindings(type));
    }

    @ApiOperation("注册或绑定设备，新设备密钥仅返回一次")
    @PreAuthorize("@ss.hasPermi('nursing:device:add')")
    @Log(title = "注册或绑定设备", businessType = BusinessType.INSERT, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/register")
    public AjaxResult register(@Validated @RequestBody DeviceForm form)
    {
        return success(service.register(form, getUsername()));
    }

    @ApiOperation("读取设备信息和云端状态")
    @PreAuthorize("@ss.hasPermi('nursing:device:query')")
    @GetMapping("/{iotId}")
    public AjaxResult detail(@PathVariable String iotId)
    {
        return success(service.detail(iotId));
    }

    @ApiOperation("读取设备最近上报的各项属性")
    @PreAuthorize("@ss.hasPermi('nursing:device:query')")
    @GetMapping("/queryServiceProperties/{iotId}")
    public AjaxResult properties(@PathVariable String iotId)
    {
        return success(service.properties(iotId));
    }

    @ApiOperation("编辑名称或调整设备绑定")
    @PreAuthorize("@ss.hasPermi('nursing:device:edit')")
    @Log(title = "编辑设备", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody DeviceForm form)
    {
        service.edit(form, getUsername());
        return success();
    }

    @ApiOperation("删除设备或解除已有设备的绑定")
    @PreAuthorize("@ss.hasPermi('nursing:device:remove')")
    @Log(title = "删除或解绑设备", businessType = BusinessType.DELETE)
    @DeleteMapping("/{iotId}")
    public AjaxResult remove(@PathVariable String iotId)
    {
        service.remove(iotId);
        return success();
    }

    @ApiOperation("向门禁设备下发开门指令")
    @PreAuthorize("@ss.hasPermi('nursing:device:open')")
    @Log(title = "门禁开门", businessType = BusinessType.OTHER)
    @PostMapping("/open/{iotId}")
    public AjaxResult open(@PathVariable String iotId)
    {
        return success(service.open(iotId, getUsername()) ? 1 : 0);
    }

    @ApiOperation("按时间范围读取服务调用记录")
    @PreAuthorize("@ss.hasPermi('nursing:device:query')")
    @GetMapping("/commands/{iotId}")
    public AjaxResult commands(@PathVariable String iotId, @RequestParam(defaultValue = "24") int hours)
    {
        return success(service.commands(iotId, hours));
    }
}
