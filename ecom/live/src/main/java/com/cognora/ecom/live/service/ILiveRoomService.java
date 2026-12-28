package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveRoomDetail;

public interface ILiveRoomService extends IService<LiveRoom> {

    Page<LiveRoom> pageQuery(int page, int size, String status, String keyword, String anchorId);

    LiveRoom createRoom(LiveRoom room);

    LiveRoom updateRoom(Long id, LiveRoom patch);

    LiveRoom startRoom(Long id);

    LiveRoom endRoom(Long id);

    LiveRoomDetail roomDetail(Long id, boolean onShelfOnly);

    int view(Long roomId);

    long like(Long roomId, String userId);

    void removeRoom(Long id);
}
