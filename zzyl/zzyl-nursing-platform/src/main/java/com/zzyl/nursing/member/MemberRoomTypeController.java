package com.zzyl.nursing.member;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.file.AttachmentPaths;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.oss.AttachmentStorage;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 向访客展示已启用的房型及其图片。
 *
 * @author zzyl
 */
@Api(tags = "小程序房型")
@RestController
@RequestMapping("/member/roomTypes")
public class MemberRoomTypeController
{
    private final FacilityService facilities;
    private final AttachmentStorage storage;

    public MemberRoomTypeController(FacilityService facilities, AttachmentStorage storage)
    {
        this.facilities = facilities;
        this.storage = storage;
    }

    @ApiOperation("小程序首页展示已启用房型")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult list(@RequestParam(name = "status", defaultValue = "1") int status, HttpServletRequest request)
    {
        if (status != 1)
        {
            return AjaxResult.success(List.of());
        }
        RoomType query = new RoomType();
        query.setStatus(1);
        String base = request.getRequestURL().toString().replaceAll("/+$", "");
        return AjaxResult.success(facilities.types(query).stream().map(room -> Map.of(
            "id", room.getId(), "name", room.getName(),
            "introduction", room.getIntroduction() == null ? "" : room.getIntroduction(),
            "photo", hasPhoto(room) ? base + "/" + room.getId() + "/photo" : ""
        )).collect(Collectors.toList()));
    }

    @ApiOperation("查看启用房型的展示图片")
    @GetMapping("/{id}/photo")
    public void photo(@PathVariable("id") Long id, HttpServletResponse response) throws Exception
    {
        RoomType room;
        try
        {
            room = facilities.type(id);
        }
        catch (ServiceException missing)
        {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (!Integer.valueOf(1).equals(room.getStatus()) || !hasPhoto(room))
        {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String[] parts = room.getPhoto().substring(AttachmentPaths.ROOT.length()).split("/", 2);
        response.setContentType(AttachmentStorage.contentType(parts[1]));
        storage.read(parts[0], parts[1], response.getOutputStream());
    }

    private boolean hasPhoto(RoomType room)
    {
        return room.getPhoto() != null && room.getPhoto().matches(AttachmentPaths.ROOM);
    }
}
