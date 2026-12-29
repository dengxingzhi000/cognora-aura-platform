package com.cognora.platform.system.notification.metrics;

import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class NotificationMetricsRecorder {
    private final MeterRegistry meterRegistry;

    public NotificationMetricsRecorder(ObjectProvider<MeterRegistry> meterRegistry) {
        this.meterRegistry = meterRegistry.getIfAvailable();
    }

    public MetricsContext start(NotificationChannel channel) {
        if (meterRegistry == null) {
            return MetricsContext.disabled(channel);
        }
        return MetricsContext.enabled(channel, Timer.start(meterRegistry));
    }

    public void recordAttempt(NotificationChannel channel) {
        if (meterRegistry == null) {
            return;
        }
        meterRegistry.counter("notification.send.attempts", "channel", channel.name())
                .increment();
    }

    public void recordRetry(NotificationChannel channel) {
        if (meterRegistry == null) {
            return;
        }
        meterRegistry.counter("notification.send.retries", "channel", channel.name())
                .increment();
    }

    public void recordSkipped(NotificationChannel channel) {
        if (meterRegistry == null) {
            return;
        }
        meterRegistry.counter("notification.send.skipped", "channel", channel.name())
                .increment();
    }

    public void recordOutcome(MetricsContext context, NotificationDeliveryStatus status) {
        if (context.disabled() || meterRegistry == null) {
            return;
        }
        String outcome = outcomeLabel(status);
        meterRegistry.counter("notification.send." + outcome,
                "channel", context.channel().name())
                .increment();
        context.sample().stop(Timer.builder("notification.send.latency")
                .tag("channel", context.channel().name())
                .tag("outcome", outcome)
                .register(meterRegistry));
    }

    /** 指标标签：沿用既有的 success/failure 计数名，新增 skipped。 */
    private static String outcomeLabel(NotificationDeliveryStatus status) {
        return switch (status) {
            case SUCCESS -> "success";
            case FAILED -> "failure";
            case SKIPPED -> "skipped";
        };
    }

    public record MetricsContext(NotificationChannel channel, Timer.Sample sample, boolean disabled) {
        private static MetricsContext disabled(NotificationChannel channel) {
            return new MetricsContext(channel, null, true);
        }

        private static MetricsContext enabled(NotificationChannel channel, Timer.Sample sample) {
            return new MetricsContext(channel, sample, false);
        }
    }
}
