package com.cognora.ecom.live.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 直播实时互动 Phase 1 配置（前缀 {@code cognora.live}）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "cognora.live")
public class LiveProperties {

    private Moderation moderation = new Moderation();
    private Chat chat = new Chat();
    private Like like = new Like();
    private Presence presence = new Presence();
    private Ticket ticket = new Ticket();

    @Data
    public static class Moderation {
        /** 敏感词（大小写不敏感匹配），空词条忽略。 */
        private List<String> blockedWords = new ArrayList<>();
        private int maxMessageLength = 500;
    }

    @Data
    public static class Chat {
        private long minIntervalMs = 2000;
        private int maxPerMinute = 20;
    }

    @Data
    public static class Like {
        private int maxPerMinute = 30;
        private long batchFlushIntervalMs = 200;
        private long broadcastThrottleMs = 1000;
    }

    @Data
    public static class Presence {
        private long onlineBroadcastThrottleMs = 5000;
        private int beatTtlSeconds = 15;
        private int peakTtlSeconds = 86400;
        private long flushLockMs = 30000;
        private long flushIntervalMs = 30000;
    }

    @Data
    public static class Ticket {
        private int ttlSeconds = 60;
    }
}
