package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.dto.InternalMessageRequest;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.vo.LiveMessageView;

import java.util.List;

public interface ILiveMessageService extends IService<LiveMessage> {

    List<LiveMessageView> listLatest(Long roomId, Long afterId, int limit);

    LiveMessageView post(Long roomId, String content, String type, Long productId,
                         String userId, String nickname);

    LiveMessageView postInternal(Long roomId, InternalMessageRequest request);
}
