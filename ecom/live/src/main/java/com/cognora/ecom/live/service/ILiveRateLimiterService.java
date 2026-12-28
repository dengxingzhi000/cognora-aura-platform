package com.cognora.ecom.live.service;

/**
 * 弹幕/点赞的 Redis 限流（Lua 原子操作）。Redis 不可用时 fail-open。
 */
public interface ILiveRateLimiterService {

    enum ChatDecision {
        ALLOWED,
        TOO_FAST,
        RATE_LIMITED
    }

    ChatDecision checkChat(Long roomId, String userId);

    boolean checkLike(Long roomId, String userId);
}
