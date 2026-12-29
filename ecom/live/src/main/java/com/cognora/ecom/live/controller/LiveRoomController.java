package com.cognora.ecom.live.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveRoomDetail;
import com.cognora.ecom.live.domain.vo.WsTicketResponse;
import com.cognora.ecom.live.service.ILiveRoomService;
import com.cognora.ecom.live.service.ILiveTicketService;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播间", description = "直播间的创建、开播/下播、房间聚合详情与观看点赞。")
public class LiveRoomController {

    private final ILiveRoomService roomService;
    private final ILiveTicketService ticketService;

    @Operation(summary = "分页查询直播间", description = "按状态、主播与标题关键字分页查询直播间。")
    @GetMapping("/rooms/page")
    @PreAuthorize("hasAuthority('live:room:page')")
    public Page<LiveRoom> page(@Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                               @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size,
                               @Parameter(description = "状态：PENDING/LIVE/ENDED") @RequestParam(required = false) String status,
                               @Parameter(description = "标题关键字") @RequestParam(required = false) String keyword,
                               @Parameter(description = "主播 ID") @RequestParam(required = false) String anchorId) {
        return roomService.pageQuery(page, size, status, keyword, anchorId);
    }

    @Operation(summary = "查询直播间详情", description = "管理端按 ID 读取直播间与小黄车商品。")
    @GetMapping("/rooms/detail/{id}")
    @PreAuthorize("hasAuthority('live:room:view')")
    public LiveRoomDetail detail(@Parameter(description = "直播间 ID") @PathVariable Long id) {
        return roomService.roomDetail(id, false);
    }

    @Operation(summary = "创建直播间", description = "创建一个待开播的直播间；roomNo 为空时由服务端生成。")
    @PostMapping("/rooms")
    @PreAuthorize("hasAuthority('live:room:create')")
    @AuditLog(operation = "创建直播间", businessType = "LIVE", riskLevel = 3)
    public LiveRoom create(@RequestBody LiveRoom room) {
        log.info("[API] Create live room: title={}", LogUtils.sanitizeForLog(room.getTitle()));
        return roomService.createRoom(room);
    }

    @Operation(summary = "更新直播间", description = "更新标题、封面、简介、主播与排期；状态只能通过开播/下播推进。")
    @PutMapping("/rooms/{id}")
    @PreAuthorize("hasAuthority('live:room:update')")
    @AuditLog(operation = "更新直播间", businessType = "LIVE", riskLevel = 2)
    public LiveRoom update(@Parameter(description = "直播间 ID") @PathVariable Long id,
                           @RequestBody LiveRoom patch) {
        log.info("[API] Update live room: id={}", id);
        return roomService.updateRoom(id, patch);
    }

    @Operation(summary = "删除直播间", description = "删除直播间并移除其商品链接。")
    @DeleteMapping("/rooms/{id}")
    @PreAuthorize("hasAuthority('live:room:delete')")
    @AuditLog(operation = "删除直播间", businessType = "LIVE", riskLevel = 4)
    public boolean delete(@Parameter(description = "直播间 ID") @PathVariable Long id) {
        log.info("[API] Delete live room: id={}", id);
        roomService.removeRoom(id);
        return true;
    }

    @Operation(summary = "开播", description = "把待开播或已结束的直播间置为直播中。")
    @PostMapping("/rooms/{id}/start")
    @PreAuthorize("hasAuthority('live:room:start')")
    @AuditLog(operation = "直播间开播", businessType = "LIVE", riskLevel = 3)
    public LiveRoom start(@Parameter(description = "直播间 ID") @PathVariable Long id) {
        log.info("[API] Start live room: id={}", id);
        return roomService.startRoom(id);
    }

    @Operation(summary = "下播", description = "结束直播并记录结束时间。")
    @PostMapping("/rooms/{id}/end")
    @PreAuthorize("hasAuthority('live:room:end')")
    @AuditLog(operation = "直播间下播", businessType = "LIVE", riskLevel = 3)
    public LiveRoom end(@Parameter(description = "直播间 ID") @PathVariable Long id) {
        log.info("[API] End live room: id={}", id);
        return roomService.endRoom(id);
    }

    @Operation(summary = "前台直播间详情", description = "买家侧读取直播间与上架商品；无需管理权限。")
    @GetMapping("/rooms/{roomId}/detail")
    public LiveRoomDetail publicDetail(@Parameter(description = "直播间 ID") @PathVariable Long roomId) {
        return roomService.roomDetail(roomId, true);
    }

    @Operation(summary = "记录观看", description = "进入直播间时累加观看人数并更新峰值。")
    @PostMapping("/rooms/{roomId}/view")
    public int view(@Parameter(description = "直播间 ID") @PathVariable Long roomId) {
        return roomService.view(roomId);
    }

    @Operation(summary = "点赞直播间", description = "累加直播间点赞数并返回最新值。")
    @PostMapping("/rooms/{roomId}/like")
    public long like(@Parameter(description = "直播间 ID") @PathVariable Long roomId) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        return roomService.like(roomId, userId);
    }

    @Operation(summary = "签发实时连接票据", description = "买家进入直播中房间时换取 60 秒一次性 WebSocket 票据。")
    @PostMapping("/rooms/{roomId}/ws-ticket")
    public WsTicketResponse wsTicket(@Parameter(description = "直播间 ID") @PathVariable Long roomId) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        return ticketService.issue(roomId, userId);
    }
}
