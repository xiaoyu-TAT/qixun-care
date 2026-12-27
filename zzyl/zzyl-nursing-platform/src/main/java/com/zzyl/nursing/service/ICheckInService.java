package com.zzyl.nursing.service;

import java.util.List;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.vo.CheckInDetailVo;
import com.zzyl.nursing.vo.CheckInListVo;

/**
 * 办理入住并查询各次入住登记的老人、费用和合同资料。
 *
 * @author zzyl
 */
public interface ICheckInService
{
    /**
     * 查询当前有效的在住记录，仅向有详情权限的用户提供头像。
     *
     * @param elderName 老人姓名，可按部分姓名查询
     * @param idNumber 老人身份证号，按完整号码匹配
     * @return 当前页的在住记录，证件号已脱敏
     */
    List<CheckInListVo> pageQuery(String elderName, String idNumber);

    /**
     * 按入住状态或到期提醒范围筛选登记记录。
     *
     * @param elderName 老人姓名，可按部分姓名查询
     * @param idNumber 老人身份证号，按完整号码匹配
     * @param scope 入住状态、未退住范围或指定天数内的到期提醒
     * @return 符合筛选条件的入住记录，证件号已脱敏
     */
    List<CheckInListVo> search(String elderName, String idNumber, String scope);

    /**
     * 预占空闲床位并核对实时费用，登记本次入住及合同。
     *
     * @param form 老人、家属、入住配置和签约资料
     * @param operator 办理人的登录名
     * @return 成功办理的入住笔数
     */
    int apply(CheckInApplyDto form, String operator);

    /**
     * 按入住记录组装详情，已退住的记录仅使用该次留存的老人基本信息。
     *
     * @param id 入住记录编号
     * @return 本次入住的老人、家属、费用配置和合同资料
     */
    CheckInDetailVo detail(Long id);

    /**
     * 查询床位当前有效的入住详情，排除预留和已到期的记录。
     *
     * @param bedId 床位编号对应的主键
     * @return 该床位当前在住老人的入住详情
     */
    CheckInDetailVo activeByBed(Long bedId);
}
