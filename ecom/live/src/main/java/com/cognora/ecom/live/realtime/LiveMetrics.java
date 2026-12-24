package com.cognora.ecom.live.realtime;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 直播实时互动指标收口。
 */
@Component
@RequiredArgsConstructor
public class LiveMetrics {

    private final MeterRegistry registry;

    public void eventPublished(LiveEventType type) {
        registry.counter("live.events.published", "type", type.name()).increment();
    }

    public void eventPublishFailed() {
        registry.counter("live.events.publish.failures").increment();
    }

    public void rateLimitRejected(String type) {
        registry.counter("live.ratelimit.rejected", "type", type).increment();
    }

    public void moderationBlocked() {
        registry.counter("live.moderation.blocked").increment();
    }

    public void rateLimitDegraded() {
        registry.counter("live.ratelimit.degraded").increment();
    }

    public void presenceFlush(Duration duration) {
        Timer.builder("live.presence.flush")
                .publishPercentileHistogram()
                .register(registry)
                .record(duration);
    }

    public void likeBatchFlush(Duration duration) {
        Timer.builder("live.like.hotkey.batch")
                .publishPercentileHistogram()
                .register(registry)
                .record(duration);
    }
}
