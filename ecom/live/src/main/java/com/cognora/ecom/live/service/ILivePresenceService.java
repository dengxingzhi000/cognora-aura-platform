package com.cognora.ecom.live.service;

import com.cognora.ecom.live.domain.vo.PresenceSnapshot;

/**
 * 在线人数 presence：读取 Phase 2 实时网关上报的节点计数并维护房间键。
 */
public interface ILivePresenceService {

    /**
     * 当前在线/峰值快照；Redis 不可用时返回 (0, 0, true)，永不抛异常。
     */
    PresenceSnapshot snapshot(Long roomId);

    int online(Long roomId);

    /**
     * 开播：初始化峰值/在线键、清空旧 presence、加入活跃房间集合。Redis 失败只告警。
     */
    void activateRoom(Long roomId, int dbPeak);

    /**
     * 现有 LIVE 房间（部署前遗留/种子房间）首次互动时登记为活跃房间：
     * 仅在缺失时初始化峰值与在线键，不清空已有 presence / 在线连接。Redis 失败只告警。
     */
    void ensureActiveRoom(Long roomId, int dbPeak);

    /**
     * 下播/删除：清理 presence、心跳、在线键与活跃房间集合。Redis 失败只告警。
     */
    void deactivateRoom(Long roomId);
}
