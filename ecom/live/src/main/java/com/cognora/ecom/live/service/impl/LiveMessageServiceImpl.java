package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.InternalMessageRequest;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveMessageView;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.service.ILiveMessageService;
import com.cognora.ecom.live.service.ILiveModerationService;
import com.cognora.ecom.live.service.ILiveRateLimiterService;
import com.cognora.platform.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveMessageServiceImpl extends ServiceImpl<LiveMessageMapper, LiveMessage>
        implements ILiveMessageService {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;
    private static final String DEFAULT_NICKNAME = "观众";

    private final LiveRoomMapper roomMapper;
    private final ILiveRateLimiterService rateLimiter;
    private final ILiveModerationService moderation;
    private final LiveEventBroadcaster broadcaster;

    @Override
    public List<LiveMessageView> listLatest(Long roomId, Long afterId, int limit) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        int size = limit < 1 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<LiveMessage> messages;
        if (afterId != null) {
            messages = list(new LambdaQueryWrapper<LiveMessage>()
                    .eq(LiveMessage::getRoomId, roomId)
                    .gt(LiveMessage::getId, afterId)
                    .orderByAsc(LiveMessage::getId)
                    .last("LIMIT " + size));
            return messages.stream().map(LiveMessageView::from).toList();
        }
        List<LiveMessage> latest = list(new LambdaQueryWrapper<LiveMessage>()
                .eq(LiveMessage::getRoomId, roomId)
                .orderByDesc(LiveMessage::getId)
                .last("LIMIT " + size));
        List<LiveMessage> chronological = new ArrayList<>(latest);
        Collections.reverse(chronological);
        return chronological.stream().map(LiveMessageView::from).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveMessageView post(Long roomId, String content, String type, Long productId,
                                String userId, String nickname) {
        return doPost(roomId, content, type, productId, userId, nickname, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveMessageView postInternal(Long roomId, InternalMessageRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request is required");
        }
        if (!StringUtils.hasText(request.getUserId())) {
            throw new IllegalArgumentException("userId is required");
        }
        String nickname = StringUtils.hasText(request.getNickname())
                ? request.getNickname() : DEFAULT_NICKNAME;
        return doPost(roomId, request.getContent(), LiveStatuses.MESSAGE_CHAT, null,
                request.getUserId(), nickname, request.getClientMsgId());
    }

    /**
     * 弹幕写入公共流程：治理校验 → 房间校验 → 限流 → 落库 → 事务提交后广播。
     * 内部写接口需要回写 {@code clientMsgId} 到广播载荷，因此不与非内部入口互相自调用。
     */
    private LiveMessageView doPost(Long roomId, String content, String type, Long productId,
                                   String userId, String nickname, String clientMsgId) {
        String sanitized = moderation.sanitize(content);
        moderation.validate(sanitized);
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new BusinessException(409, HttpStatus.CONFLICT, "ROOM_NOT_LIVE");
        }
        ILiveRateLimiterService.ChatDecision decision = rateLimiter.checkChat(roomId, userId);
        if (decision == ILiveRateLimiterService.ChatDecision.TOO_FAST) {
            throw new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "CHAT_TOO_FAST");
        }
        if (decision == ILiveRateLimiterService.ChatDecision.RATE_LIMITED) {
            throw new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "CHAT_RATE_LIMITED");
        }
        LiveMessage message = new LiveMessage()
                .setRoomId(roomId)
                .setUserId(userId)
                .setNickname(nickname)
                .setContent(sanitized)
                .setType(StringUtils.hasText(type) ? type : LiveStatuses.MESSAGE_CHAT)
                .setProductId(productId)
                .setCreatedAt(LocalDateTime.now());
        save(message);
        LiveMessageView view = LiveMessageView.from(message);
        view.setClientMsgId(clientMsgId);
        broadcaster.publishAfterCommit(LiveEventType.MESSAGE, roomId, view);
        return view;
    }
}
