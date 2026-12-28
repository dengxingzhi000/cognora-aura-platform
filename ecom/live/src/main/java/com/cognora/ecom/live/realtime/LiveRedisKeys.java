package com.cognora.ecom.live.realtime;

/**
 * 直播实时互动 Redis key 工厂。所有房间级 key 都包含 tenantId；票据与全局协调 key 例外，
 * 其中票据 key 的值包含 tenantId，全局 SET 的 member 使用 {@code tenant:room} 编码。
 */
public final class LiveRedisKeys {

    private LiveRedisKeys() {
    }

    public static String eventsChannel(String tenantId, Long roomId) {
        return "live:events:" + tenantId + ":" + roomId;
    }

    public static String presence(String tenantId, Long roomId) {
        return "live:presence:" + tenantId + ":" + roomId;
    }

    public static String presenceBeat(String tenantId, Long roomId, String node) {
        return "live:presence:beat:" + tenantId + ":" + roomId + ":" + node;
    }

    public static String online(String tenantId, Long roomId) {
        return "live:online:" + tenantId + ":" + roomId;
    }

    public static String peak(String tenantId, Long roomId) {
        return "live:peak:" + tenantId + ":" + roomId;
    }

    public static String likeTotal(String tenantId, Long roomId) {
        return "live:like:total:" + tenantId + ":" + roomId;
    }

    public static String likeRate(String tenantId, Long roomId, String userId) {
        return "live:like:rate:" + tenantId + ":" + roomId + ":" + userId;
    }

    public static String chatRate(String tenantId, Long roomId, String userId) {
        return "live:chat:rate:" + tenantId + ":" + roomId + ":" + userId;
    }

    public static String chatLast(String tenantId, Long roomId, String userId) {
        return "live:chat:last:" + tenantId + ":" + roomId + ":" + userId;
    }

    public static String activeRooms() {
        return "live:active:rooms";
    }

    public static String likeDirty() {
        return "live:like:dirty";
    }

    public static String viewerBcast(String tenantId, Long roomId) {
        return "live:viewer:bcast:" + tenantId + ":" + roomId;
    }

    public static String likeBcast(String tenantId, Long roomId) {
        return "live:like:bcast:" + tenantId + ":" + roomId;
    }

    public static String wsTicket(String ticket) {
        return "live:ws:ticket:" + ticket;
    }

    public static String flushLock() {
        return "live:flush:lock";
    }
}
