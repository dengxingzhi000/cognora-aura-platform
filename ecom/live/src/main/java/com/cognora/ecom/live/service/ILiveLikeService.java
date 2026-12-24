package com.cognora.ecom.live.service;

/**
 * 点赞热 key 聚合：本地累加 + 定时批量回写 Redis，Redis 不可用时由调用方回退数据库。
 */
public interface ILiveLikeService {

    /**
     * 点赞：限流通过后本地累加并返回当前近似总数。
     */
    long like(Long roomId, String userId);

    /**
     * 当前总数：有本地计数器返回 base + pending，否则读取 Redis。
     */
    long currentTotal(Long roomId);

    /**
     * 开播初始化：本地基数与 Redis 总数都以数据库值为起点。
     */
    void initRoom(Long roomId, long dbLikeCount);

    /**
     * 定时批量 flush 所有本地未刷新增量。
     */
    void flushPending();

    /**
     * 同步刷某个房间，返回当前总数。
     */
    long forceFlush(Long roomId);

    /**
     * 下播/删除时清理该房间的本地计数器与 Redis 键。
     */
    void reset(Long roomId);
}
