package com.cognora.platform.system.notification.channel;

import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 邮件通道通知器（占位实现）。
 *
 * <p>尚未接入真实邮件服务商，只把通知内容写进日志，因此如实返回
 * {@link NotificationDeliveryStatus#SKIPPED}。真正的邮件投递由通知服务
 * （platform/notify，Kafka topic {@code cognora.notify.events}）负责。</p>
 */
@Component
@Slf4j
public class EmailChannelNotifier implements ChannelNotifier {

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public NotificationDeliveryStatus send(NotificationCommand command) {
        if (command == null || !StringUtils.hasText(command.getEmail())) {
            log.debug("Skip email notification: missing recipient. refId={}",
                    command != null ? command.getReferenceId() : null);
            return NotificationDeliveryStatus.SKIPPED;
        }
        log.info("[Email][未接入服务商] to={}, subject={}, template={}, ref={}, payload={}",
                command.getEmail(),
                command.getSubject(),
                command.getTemplateCode(),
                command.getReferenceId(),
                command.getContent());
        return NotificationDeliveryStatus.SKIPPED;
    }
}
