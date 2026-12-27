package com.zzyl.nursing.mapper;

import java.util.List;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.Floor;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.vo.TreeVo;

/**
 * 房型容量、楼层、房间和床位资源的数据访问接口。
 *
 * @author zzyl
 */
public interface FacilityMapper
{
    /**
     * 按房型名称和启用状态筛选房型。
     *
     * @param query 含名称关键字及状态的筛选条件
     * @return 按主键升序排列的房型列表
     */
    List<RoomType> types(RoomType query);

    /**
     * 读取指定房型的床位容量、价格和展示信息。
     *
     * @param id 房型主键
     * @return 房型详情，记录不存在时返回 {@code null}
     */
    RoomType type(Long id);

    /**
     * 锁定房型，供修改容量或调整房间时核对状态。
     *
     * @param id 房型主键
     * @return 锁定的房型，记录不存在时返回 {@code null}
     */
    RoomType lockType(Long id);

    /**
     * 计算该房型下单个房间已配置床位数的最大值。
     *
     * @param typeId 房型主键
     * @return 各房间中最大的床位数，尚未配置床位时为 0
     */
    int maxBeds(Long typeId);

    /**
     * 新增房型，保存容量、单价和展示资料并回填主键。
     *
     * @param type 待登记的房型及创建人
     * @return 新增的房型条数
     */
    int insertType(RoomType type);

    /**
     * 按主键更新房型资料、容量、价格及启用状态。
     *
     * @param type 含主键、变更内容和操作人的房型
     * @return 更新的房型条数
     */
    int updateType(RoomType type);

    /**
     * 按主键删除房型定义。
     *
     * @param id 待删除的房型主键
     * @return 删除的房型条数
     */
    int deleteType(Long id);

    /**
     * 按楼层编码和主键依次查询楼层。
     *
     * @return 包含名称和编码的楼层列表
     */
    List<Floor> floors();

    /**
     * 查询单个楼层的名称与编码。
     *
     * @param id 楼层主键
     * @return 楼层详情，记录不存在时返回 {@code null}
     */
    Floor floor(Long id);

    /**
     * 登记楼层名称和编码并回填主键。
     *
     * @param floor 待登记的楼层及创建人
     * @return 新增的楼层条数
     */
    int insertFloor(Floor floor);

    /**
     * 更新指定楼层的名称和编码。
     *
     * @param floor 含主键、新名称、编码和操作人的楼层
     * @return 更新的楼层条数
     */
    int updateFloor(Floor floor);

    /**
     * 按主键删除楼层记录。
     *
     * @param id 待删除的楼层主键
     * @return 删除的楼层条数
     */
    int deleteFloor(Long id);

    /**
     * 按房间和床位的排序号查询房间，保留尚未配置床位的房间。
     *
     * @param floorId 楼层主键，传入 {@code null} 时查询所有楼层
     * @return 带房型、楼层及床位明细的房间列表
     */
    List<Room> rooms(Long floorId);

    /**
     * 联查房间所属楼层、房型和当前价格。
     *
     * @param id 房间主键
     * @return 房间及房型详情，记录不存在时返回 {@code null}
     */
    Room room(Long id);

    /**
     * 锁定房间及关联资料，供复核房间归属、房型容量和床位费。
     *
     * @param id 房间主键
     * @return 锁定的房间和关联房型信息，未匹配时返回 {@code null}
     */
    Room lockRoom(Long id);

    /**
     * 在指定楼层创建房间，关联房型并回填主键。
     *
     * @param room 包含楼层、房型、房号和排序号的房间
     * @return 新增的房间条数
     */
    int insertRoom(Room room);

    /**
     * 在所属楼层不变的条件下更新房号、房型和排序号。
     *
     * @param room 携带房间主键和原楼层主键的修改内容
     * @return 更新的房间条数，楼层不匹配时为 0
     */
    int updateRoom(Room room);

    /**
     * 按主键删除房间记录。
     *
     * @param id 待删除的房间主键
     * @return 删除的房间条数
     */
    int deleteRoom(Long id);

    /**
     * 按排序号和主键查询床位及占用状态。
     *
     * @param roomId 房间主键，传入 {@code null} 时查询全部房间
     * @return 含床位编号和状态的床位列表
     */
    List<Bed> beds(Long roomId);

    /**
     * 查询指定床位的房间归属和占用状态。
     *
     * @param id 床位主键
     * @return 床位详情，记录不存在时返回 {@code null}
     */
    Bed bed(Long id);

    /**
     * 在指定房间新增空闲床位并回填主键。
     *
     * @param bed 含所属房间、床位编号和排序号的床位
     * @return 新增的床位条数
     */
    int insertBed(Bed bed);

    /**
     * 仅在房间归属未变且床位空闲时更新床位编号和排序号。
     *
     * @param bed 携带床位主键和原房间主键的修改内容
     * @return 成功更新的空闲床位数
     */
    int updateBed(Bed bed);

    /**
     * 仅删除当前仍空闲的床位。
     *
     * @param id 待删除的床位主键
     * @return 删除的床位数，床位已占用时为 0
     */
    int deleteBed(Long id);

    /**
     * 查询启用房型下的空床，或关联当前有效入住与合同的在住床位。
     *
     * @param status 床位状态，0 为空闲，1 为已入住
     * @return 按楼层、房间、床位分组的选择树
     */
    List<TreeVo> bedTree(int status);
}
