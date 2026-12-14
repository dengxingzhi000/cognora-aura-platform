package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.entity.LiveMessage;

import java.util.List;

public interface ILiveMessageService extends IService<LiveMessage> {

    List<LiveMessage> listLatest(Long roomId, Long afterId, int limit);

    LiveMessage post(Long roomId, String content, String type, Long productId,
                     String userId, String nickname);
}
