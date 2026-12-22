package com.zzyl.nursing.mapper;

import java.util.List;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.Floor;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.vo.TreeVo;

public interface FacilityMapper
{
    List<RoomType> types(RoomType query);
    RoomType type(Long id);
    RoomType lockType(Long id);
    int maxBeds(Long typeId);
    int insertType(RoomType type);
    int updateType(RoomType type);
    int deleteType(Long id);

    List<Floor> floors();
    Floor floor(Long id);
    int insertFloor(Floor floor);
    int updateFloor(Floor floor);
    int deleteFloor(Long id);

    List<Room> rooms(Long floorId);
    Room room(Long id);
    Room lockRoom(Long id);
    int insertRoom(Room room);
    int updateRoom(Room room);
    int deleteRoom(Long id);

    List<Bed> beds(Long roomId);
    Bed bed(Long id);
    int insertBed(Bed bed);
    int updateBed(Bed bed);
    int deleteBed(Long id);

    List<TreeVo> bedTree(int status);
}
