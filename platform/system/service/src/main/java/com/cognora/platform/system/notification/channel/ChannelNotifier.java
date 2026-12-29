package com.cognora.platform.system.notification.channel;

import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;

/**
 * SPI for channel-specific notification delivery.
 *
 * <p>实现方必须如实回报投递结果：通道尚未接入真实实现时返回
 * {@link NotificationDeliveryStatus#SKIPPED}，不能返回成功——否则审计里会留下
 * "已发送" 的记录，而收件人其实什么都没收到。</p>
 */
public interface ChannelNotifier {

    NotificationChannel channel();

    /**
     * 投递通知。
     *
     * @param command 通知命令
     * @return 投递结果；{@link NotificationDeliveryStatus#SKIPPED} 表示通道未接入真实实现
     */
    NotificationDeliveryStatus send(NotificationCommand command);
}
