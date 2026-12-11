package com.cognora.platform.common.redis.script;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 缓存里取出脚本时要把通配符类型收窄成调用方要的 {@code RedisScript<T>}，
 * 这个收窄必须是安全的：缓存里如果躺着一个结果类型对不上的脚本，
 * {@code load} 要当场报错，而不是把它当成 {@code RedisScript<T>} 递出去。
 */
class RedisLuaScriptLoaderTypeSafetyTest {

    private static final String SCRIPT = "lua/inventory/deduct_stock.lua";

    @BeforeEach
    void setUp() {
        RedisLuaScriptLoader.clearCache();
    }

    @Test
    void loadedScriptDeclaresTheRequestedResultType() {
        RedisScript<Long> script = RedisLuaScriptLoader.load(SCRIPT, Long.class);

        assertEquals(Long.class, script.getResultType());
    }

    @Test
    void cachedScriptIsTheSameInstanceForTheSameKey() {
        RedisScript<Long> first = RedisLuaScriptLoader.load(SCRIPT, Long.class);
        RedisScript<Long> second = RedisLuaScriptLoader.load(SCRIPT, Long.class);

        assertSame(first, second);
    }

    @Test
    void shouldRejectACachedScriptWhoseResultTypeDoesNotMatchTheRequest() {
        // 往缓存里塞一个结果类型对不上的脚本（键却声称是 Long），
        // load 必须拒绝把它当成 RedisScript<Long> 返回。
        Map<String, RedisScript<?>> cache = cache();
        cache.put(SCRIPT + ":" + Long.class.getName(),
                new DefaultRedisScript<>("return 1", String.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> RedisLuaScriptLoader.load(SCRIPT, Long.class));

        assertTrue(failure.getMessage().contains(String.class.getName()),
                "异常信息应指出实际的结果类型");
    }

    @SuppressWarnings("unchecked")
    private Map<String, RedisScript<?>> cache() {
        return (Map<String, RedisScript<?>>) ReflectionTestUtils
                .getField(RedisLuaScriptLoader.class, "CACHE");
    }
}
