package com.cognora.ecom.live.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 直播互动 Lua 脚本（fail-fast：脚本缺失时启动失败）。
 */
@Configuration
public class LiveRedisScriptsConfig {

    @Bean("chatRateLimitScript")
    public DefaultRedisScript<Long> chatRateLimitScript() {
        return load("lua/live/chat_rate_limit.lua");
    }

    @Bean("likeRateLimitScript")
    public DefaultRedisScript<Long> likeRateLimitScript() {
        return load("lua/live/like_rate_limit.lua");
    }

    @Bean("likeIncrScript")
    public DefaultRedisScript<Long> likeIncrScript() {
        return load("lua/live/like_incr.lua");
    }

    private DefaultRedisScript<Long> load(String path) {
        try {
            String script = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
            return new DefaultRedisScript<>(script, Long.class);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load Redis script: " + path, ex);
        }
    }
}
