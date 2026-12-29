package com.cognora.platform.system.notification.channel;

import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 站内消息通道通知器（占位实现）。
 *
 * <p>尚未写入用户消息表，只把通知内容写进日志，因此如实返回
 * {@link NotificationDeliveryStatus#SKIPPED}。真正的站内信由通知服务
 * （platform/notify）写入 {@code sys_user_notification}。</p>
 */
@Component
@Slf4j
public class SystemMessageChannelNotifier implements ChannelNotifier {

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SYSTEM_MESSAGE;
    }

    @Override
    public NotificationDeliveryStatus send(NotificationCommand command) {
        if (command == null || !StringUtils.hasText(command.getUsername())) {
            log.debug("Skip system message: missing username. refId={}",
                    command != null ? command.getReferenceId() : null);
            return NotificationDeliveryStatus.SKIPPED;
        }
        log.info("[SystemMessage][未写入消息表] user={}, subject={}, ref={}, body={}", command.getUsername(),
                command.getSubject(), command.getReferenceId(), command.getContent());
        return NotificationDeliveryStatus.SKIPPED;
    }
}
