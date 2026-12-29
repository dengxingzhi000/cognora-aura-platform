package com.cognora.platform.system.notification;

import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 通知编排服务（邮件、站内信等）。
 *
 * <p><b>归属说明</b>：本包内的通道实现都是占位实现，只把通知内容写进日志并记录审计，
 * 并不会真正发送邮件或写入用户消息表。真正的投递由通知服务（platform/notify）承担——
 * 它消费 Kafka topic {@code cognora.notify.events} 并写入 {@code sys_user_notification}。
 * 需要真正送达用户的场景应发布该 topic，而不是依赖这里的占位通道。</p>
 */
public interface NotificationService {

    /**
     * 发送通知（完整命令）。
     */
    void send(NotificationCommand command);

    /**
     * 发送通知（便捷方法）。
     *
     * @param username     用户名（用于站内消息）
     * @param email        邮箱（用于邮件通知）
     * @param templateCode 模板编码
     * @param subject      主题
     * @param variables    模板变量
     */
    default void sendNotification(String username, String email, String templateCode,
                                  String subject, Map<String, Object> variables) {
        NotificationCommand.NotificationCommandBuilder builder = NotificationCommand.builder()
                .referenceId(UUID.randomUUID().toString())
                .templateCode(templateCode)
                .subject(subject)
                .username(username)
                .email(email);

        if (variables != null) {
            variables.forEach(builder::variable);
        }

        // 默认发送站内消息和邮件
        builder.channel(NotificationChannel.SYSTEM_MESSAGE);
        if (email != null && !email.isEmpty()) {
            builder.channel(NotificationChannel.EMAIL);
        }

        send(builder.build());
    }

    /**
     * 发送通知（指定渠道）。
     */
    default void sendNotification(String username, String email, String templateCode,
                                  String subject, Map<String, Object> variables,
                                  Set<NotificationChannel> channels) {
        NotificationCommand.NotificationCommandBuilder builder = NotificationCommand.builder()
                .referenceId(UUID.randomUUID().toString())
                .templateCode(templateCode)
                .subject(subject)
                .username(username)
                .email(email);

        if (variables != null) {
            variables.forEach(builder::variable);
        }

        if (channels != null) {
            channels.forEach(builder::channel);
        }

        send(builder.build());
    }
}
