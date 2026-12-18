package com.cognora.platform.common.web.serializer;

import com.cognora.platform.common.web.annotation.Sensitive;
import com.cognora.platform.common.web.enums.SensitiveType;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 敏感数据序列化器（Jackson 3），JSON 序列化时自动脱敏。
 *
 * @author Deng
 * @since 2025/10/30
 * @version 2.0
 */
@Slf4j
public class SensitiveJsonSerializer extends ValueSerializer<String> {
    private SensitiveType type;
    private boolean enabled = true;

    @Override
    public void serialize(String value, JsonGenerator gen, SerializationContext ctxt) {
        if (value == null || value.isEmpty() || !enabled || type == null) {
            gen.writeString(value);
            return;
        }

        try {
            gen.writeString(type.desensitize(value));
        } catch (Exception e) {
            log.error("Failed to desensitize with type {}: {}", type, e.getMessage());
            gen.writeString(value);
        }
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext ctxt, BeanProperty property) {
        if (property == null) {
            return this;
        }

        Sensitive sensitive = property.getAnnotation(Sensitive.class);
        if (sensitive == null) {
            // Looking the serializer up again for String re-selects this one and recurses.
            return this;
        }

        SensitiveJsonSerializer serializer = new SensitiveJsonSerializer();
        serializer.type = sensitive.type();
        serializer.enabled = sensitive.enabled();
        return serializer;
    }
}
