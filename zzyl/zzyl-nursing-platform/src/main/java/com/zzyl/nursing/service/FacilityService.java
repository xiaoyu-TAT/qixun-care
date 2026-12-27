package com.zzyl.nursing.service;

import java.util.List;
import java.util.function.IntSupplier;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.Floor;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.vo.TreeVo;

/**
 * 维护楼层、房型、房间和床位，变更容量时核对现有床位和入住状态。
 *
 * @author zzyl
 */
@Service
public class FacilityService
{
    private final FacilityMapper mapper;
    private final NursingLookupCache cache;

    public FacilityService(FacilityMapper mapper, NursingLookupCache cache)
    {
        this.mapper = mapper;
        this.cache = cache;
    }

    public List<RoomType> types(RoomType query) { return mapper.types(query); }
    public List<Floor> floors() { return mapper.floors(); }
    public List<Room> rooms(Long floorId) { return mapper.rooms(floorId); }
    public List<Bed> beds(Long roomId) { return mapper.beds(roomId); }

    public RoomType type(Long id) { return required(mapper.type(id), "房型"); }
    public Floor floor(Long id) { return required(mapper.floor(id), "楼层"); }
    public Room room(Long id) { return required(mapper.room(id), "房间"); }
    public Bed bed(Long id) { return required(mapper.bed(id), "床位"); }

    /** 仅用于入住时显示价格，提交和编辑仍读取实时的房间信息。 */
    public Room roomPrice(Long id)
    {
        return cache.room(id, () -> room(id));
    }

    public List<TreeVo> bedTree(int status)
    {
        if (status != 0 && status != 1)
        {
            throw new ServiceException("床位状态应为0或1");
        }
        return mapper.bedTree(status);
    }

    @Transactional(rollbackFor = Exception.class)
    public int saveType(RoomType type, boolean editing)
    {
        if (editing)
        {
            required(mapper.lockType(type.getId()), "房型");
            if (mapper.maxBeds(type.getId()) > type.getBedCount())
            {
                throw new ServiceException("房型容量不能小于现有房间的床位数");
            }
        }
        return writeHousing(() -> editing ? mapper.updateType(type) : mapper.insertType(type));
    }

    public int saveFloor(Floor floor, boolean editing)
    {
        return writeHousing(() -> editing ? mapper.updateFloor(floor) : mapper.insertFloor(floor));
    }

    @Transactional(rollbackFor = Exception.class)
    public int saveRoom(Room room, boolean editing)
    {
        RoomType type = required(mapper.lockType(room.getRoomTypeId()), "房型");
        if (type.getStatus() != 1)
        {
            throw new ServiceException("请选择已启用的房型");
        }
        if (editing)
        {
            Room current = required(mapper.lockRoom(room.getId()), "房间");
            if (!current.getFloorId().equals(room.getFloorId()))
            {
                throw new ServiceException("不支持直接变更房间所属楼层");
            }
            List<Bed> beds = mapper.beds(room.getId());
            if (beds.size() > type.getBedCount())
            {
                throw new ServiceException("现有床位数超过目标房型容量");
            }
            if (beds.stream().anyMatch(b -> b.getBedStatus() == 1))
            {
                throw new ServiceException("房间已有人入住，不能修改");
            }
        }
        return writeHousing(() -> editing ? mapper.updateRoom(room) : mapper.insertRoom(room));
    }

    @Transactional(rollbackFor = Exception.class)
    public int saveBed(Bed bed, boolean editing)
    {
        // 同一房间的增床请求串行核对剩余容量，入住状态仅由入住流程写入。
        Room room = required(mapper.lockRoom(bed.getRoomId()), "房间");
        if (!editing && !canAddBed(room))
        {
            throw new ServiceException("房型已停用或房间床位已满");
        }
        return write(() -> editing ? mapper.updateBed(bed) : mapper.insertBed(bed));
    }

    private boolean canAddBed(Room room)
    {
        return room.getTypeStatus() == 1 && mapper.beds(room.getId()).size() < room.getBedCount();
    }

    public int deleteType(Long id) { return writeHousing(() -> mapper.deleteType(id)); }
    public int deleteFloor(Long id) { return writeHousing(() -> mapper.deleteFloor(id)); }
    public int deleteRoom(Long id) { return writeHousing(() -> mapper.deleteRoom(id)); }
    public int deleteBed(Long id) { return write(() -> mapper.deleteBed(id)); }

    private static <T> T required(T row, String name)
    {
        if (row == null)
        {
            throw new ServiceException(name + "不存在，请刷新后重试");
        }
        return row;
    }

    private int writeHousing(IntSupplier operation)
    {
        int rows = write(operation);
        cache.invalidate(Region.ROOM);
        return rows;
    }

    private int write(IntSupplier operation)
    {
        try
        {
            int count = operation.getAsInt();
            if (count == 0)
            {
                throw new ServiceException("记录不存在或床位已占用，请刷新后重试");
            }
            return count;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("名称或编号已经存在");
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("存在关联记录或上级记录已删除，请核对设施信息");
        }
        catch (ConcurrencyFailureException e)
        {
            throw new ServiceException("设施正在更新，请稍后重试");
        }
    }
}
