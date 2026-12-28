package com.cognora.platform.system.service.query;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 查询服务内部共用的空值安全转换工具。
 *
 * <p>供 {@code query} 包内的跨库查询服务复用，统一处理数据库返回的 UUID 字符串、
 * 批量 ID 列表与统计计数值，避免各服务重复实现且行为不一致。</p>
 */
final class QuerySupport {

    private QuerySupport() {
    }

    /** 将数据库返回的 UUID 或字符串安全转换为 UUID，无法解析时返回 {@code null}。 */
    static UUID toUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** 过滤 {@code null} 并去重，保持原有顺序；无有效元素时返回空列表。 */
    static List<UUID> normalizeIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    /** 将数据库统计值安全转换为 int；非数值或 {@code null} 返回 {@code 0}。 */
    static int toInt(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }
}
