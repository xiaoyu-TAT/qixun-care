package com.zzyl.nursing.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.zzyl.nursing.domain.CheckIn;
import com.zzyl.nursing.domain.CheckInConfig;
import com.zzyl.nursing.domain.Contract;
import com.zzyl.nursing.domain.Elder;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.vo.CheckInConfigVo;
import com.zzyl.nursing.vo.CheckInElderVo;
import com.zzyl.nursing.vo.CheckInListVo;

/**
 * 入住办理、床位占用与长者档案的数据访问接口。
 *
 * @author zzyl
 */
public interface CheckInMapper
{
    /**
     * 按办理时间倒序查询当前有效的入住记录。
     *
     * @param elderName 长者姓名关键字
     * @param idNumber 精确匹配的证件号码
     * @param includeImage 是否允许查询在住长者的头像
     * @return 证件号码已脱敏的有效入住列表
     */
    List<CheckInListVo> pageQuery(@Param("elderName") String elderName, @Param("idNumber") String idNumber,
            @Param("includeImage") boolean includeImage);

    /**
     * 按入住状态或临近到期范围检索记录，到期筛选按剩余天数排序。
     *
     * @param elderName 长者姓名关键字
     * @param idNumber 精确匹配的证件号码
     * @param includeImage 是否允许查询在住长者的头像
     * @param scope 入住状态、未退住范围或到期天数范围
     * @return 包含实时入住状态和剩余天数的记录
     */
    List<CheckInListVo> search(@Param("elderName") String elderName, @Param("idNumber") String idNumber,
            @Param("includeImage") boolean includeImage, @Param("scope") String scope);

    /**
     * 仅在床位仍空闲时将其标为已入住。
     *
     * @param bedId 目标床位主键
     * @param operator 办理入住或换床的操作人
     * @return 成功占用时为 1，床位不存在或不再空闲时为 0
     */
    int occupy(@Param("bedId") Long bedId, @Param("operator") String operator);

    /**
     * 对启用的护理等级加共享锁，供办理入住时复核护理费。
     *
     * @param id 护理等级编号
     * @return 等级名称及费用，等级不存在或已停用时返回 {@code null}
     */
    NursingLevel lockEnabledLevel(Long id);

    /**
     * 按证件号码锁定长者档案，供办理前核对在住和退住状态。
     *
     * @param idCardNo 长者证件号码
     * @return 长者编号与状态，尚未建档时返回 {@code null}
     */
    Elder lockElder(String idCardNo);

    /**
     * 为首次入住的长者建档并回填主键。
     *
     * @param elder 含本次入住床位的长者资料
     * @return 新建的长者档案数
     */
    int insertElder(Elder elder);

    /**
     * 再次入住时更新长者资料和床位，排除在住或退住中的长者。
     *
     * @param elder 包含原档案编号和新床位的长者资料
     * @return 成功转为在住状态的档案数
     */
    int updateElder(Elder elder);

    /**
     * 保存本次入住的长者、床位和护理等级快照并回填入住编号。
     *
     * @param checkIn 本次入住登记信息
     * @return 新增的入住记录数
     */
    int insertCheckIn(CheckIn checkIn);

    /**
     * 保存本次入住的护理等级、计费期间和费用明细。
     *
     * @param config 关联入住编号的计费配置
     * @return 新增的入住配置条数
     */
    int insertConfig(CheckInConfig config);

    /**
     * 登记与本次入住及长者关联的合同。
     *
     * @param contract 含合同编号、协议路径、有效期和初始状态的合同
     * @return 新增的合同条数
     */
    int insertContract(Contract contract);

    /**
     * 读取本次入住留存的长者基本信息、状态和家属资料。
     *
     * @param id 入住编号
     * @return 入住登记快照，记录不存在时返回 {@code null}
     */
    CheckIn checkIn(Long id);

    /**
     * 按床位核对当前入住、长者和合同的有效状态。
     *
     * @param bedId 床位主键
     * @return 当前有效的入住编号，无匹配记录时返回 {@code null}
     */
    Long activeByBed(Long bedId);

    /**
     * 查询长者主档中的个人资料和证件图片引用。
     *
     * @param id 长者编号
     * @return 用于入住详情的长者当前资料
     */
    CheckInElderVo elder(Long id);

    /**
     * 联查入住期限、床位编号及护理计费配置。
     *
     * @param checkInId 入住编号
     * @return 该次入住的床位和费用详情
     */
    CheckInConfigVo config(Long checkInId);

    /**
     * 按入住编号查询签约信息和协议文件引用。
     *
     * @param checkInId 入住编号
     * @return 该次入住关联的合同
     */
    Contract contract(Long checkInId);
}
