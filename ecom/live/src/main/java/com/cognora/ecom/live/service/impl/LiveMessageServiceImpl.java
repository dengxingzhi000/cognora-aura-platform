package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.service.ILiveMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    private final LiveRoomMapper roomMapper;

    @Override
    public List<LiveMessage> listLatest(Long roomId, Long afterId, int limit) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        int size = limit < 1 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        if (afterId != null) {
            return list(new LambdaQueryWrapper<LiveMessage>()
                    .eq(LiveMessage::getRoomId, roomId)
                    .gt(LiveMessage::getId, afterId)
                    .orderByAsc(LiveMessage::getId)
                    .last("LIMIT " + size));
        }
        List<LiveMessage> latest = list(new LambdaQueryWrapper<LiveMessage>()
                .eq(LiveMessage::getRoomId, roomId)
                .orderByDesc(LiveMessage::getId)
                .last("LIMIT " + size));
        List<LiveMessage> chronological = new ArrayList<>(latest);
        Collections.reverse(chronological);
        return chronological;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveMessage post(Long roomId, String content, String type, Long productId,
                            String userId, String nickname) {
        if (!StringUtils.hasText(content)) {
            throw new IllegalArgumentException("content is required");
        }
        if (content.length() > 500) {
            throw new IllegalArgumentException("content must not exceed 500 characters");
        }
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new IllegalStateException("Room is not live: " + room.getStatus());
        }
        LiveMessage message = new LiveMessage()
                .setRoomId(roomId)
                .setUserId(userId)
                .setNickname(nickname)
                .setContent(content)
                .setType(StringUtils.hasText(type) ? type : LiveStatuses.MESSAGE_CHAT)
                .setProductId(productId)
                .setCreatedAt(LocalDateTime.now());
        save(message);
        return message;
    }
}
