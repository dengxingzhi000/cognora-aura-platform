package com.cognora.ecom.live.controller;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.InternalMessageRequest;
import com.cognora.ecom.live.domain.dto.LiveMessageRequest;
import com.cognora.ecom.live.domain.vo.LiveMessageView;
import com.cognora.ecom.live.service.ILiveMessageService;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播互动", description = "直播间弹幕消息的读取与发送。")
public class LiveMessageController {

    private final ILiveMessageService messageService;

    @Operation(summary = "读取直播消息", description = "按 afterId 增量拉取弹幕；不传时返回最近一页。")
    @GetMapping("/rooms/{roomId}/messages")
    public List<LiveMessageView> list(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                      @Parameter(description = "只取该消息 ID 之后的消息") @RequestParam(required = false) Long afterId,
                                      @Parameter(description = "返回条数") @RequestParam(defaultValue = "50") int limit) {
        return messageService.listLatest(roomId, afterId, limit);
    }

    @Operation(summary = "发送弹幕", description = "当前登录用户在直播中的房间发送一条互动消息。")
    @PostMapping("/rooms/{roomId}/messages")
    public LiveMessageView post(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                @RequestBody LiveMessageRequest request) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        String nickname = SecurityUtils.getCurrentUsername().orElse("观众");
        log.info("[API] Post live message: roomId={}, userId={}", roomId, userId);
        return messageService.post(roomId, request.getContent(), LiveStatuses.MESSAGE_CHAT,
                request.getProductId(), userId, nickname);
    }

    @Operation(summary = "内部写入弹幕", description = "供内部服务写入系统/外部业务弹幕，并回显 clientMsgId。")
    @PostMapping("/rooms/{roomId}/messages/internal")
    public LiveMessageView internalPost(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                        @RequestBody InternalMessageRequest request) {
        return messageService.postInternal(roomId, request);
    }
}
