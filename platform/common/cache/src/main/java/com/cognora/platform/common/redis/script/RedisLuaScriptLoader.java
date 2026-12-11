package com.cognora.platform.common.redis.script;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.util.FileCopyUtils;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Classpath-based Lua script loader with in-memory caching.
 * <p>
 * Loads {@code .lua} files from classpath and returns cached {@link RedisScript} instances.
 * Does NOT preload to Redis — use {@link LuaScriptRegistry} for that.
 * <p>
 * Usage:
 * <pre>
 * private static final RedisScript&lt;Long&gt; SCRIPT =
 *     RedisLuaScriptLoader.load("lua/auth/increment_and_expire.lua", Long.class);
 * </pre>
 *
 * @author Deng
 * @since 2025-11-27
 */
@Slf4j
public final class RedisLuaScriptLoader {

    private static final Map<String, RedisScript<?>> CACHE = new ConcurrentHashMap<>();

    private RedisLuaScriptLoader() {
    }

    /**
     * Load a Lua script from classpath and cache it.
     *
     * @param classpath  classpath location (e.g. "lua/auth/increment_and_expire.lua")
     * @param resultType expected return type (e.g. {@code Long.class})
     * @return cached RedisScript instance
     */
    public static <T> RedisScript<T> load(String classpath, Class<T> resultType) {
        String key = classpath + ":" + resultType.getName();
        RedisScript<?> cached = CACHE.computeIfAbsent(key, k -> {
            String scriptText = readClasspath(classpath);
            DefaultRedisScript<T> script = new DefaultRedisScript<>(scriptText, resultType);
            log.debug("Loaded Lua script: {}", classpath);
            return script;
        });
        return narrow(cached, resultType);
    }

    /**
     * 把缓存里按通配符存的脚本收窄成 {@code RedisScript<T>}。
     *
     * <p>缓存的值类型是 {@code RedisScript<?>}——同一个缓存要装不同结果类型的脚本，
     * Java 的类型系统因此无法直接把取出来的值当成 {@code RedisScript<T>}，
     * 这一步必须做一次 unchecked cast。</p>
     *
     * <p>转换之前先断言缓存里的脚本确实是按 {@code resultType} 建的（缓存键里带着
     * 结果类型，所以正常情况下必然成立）：一旦将来有人改了缓存键的格式，
     * 错误会在这里当场抛出，而不是等到 {@code RedisTemplate} 执行脚本时才在深处
     * 抛 ClassCastException。</p>
     */
    private static <T> RedisScript<T> narrow(RedisScript<?> script, Class<T> resultType) {
        Class<?> actualType = script.getResultType();
        if (actualType == null || !actualType.equals(resultType)) {
            throw new IllegalStateException("Cached Lua script result type mismatch: expected "
                    + resultType.getName() + " but was "
                    + (actualType == null ? "null" : actualType.getName()));
        }
        return (RedisScript<T>) script;
    }

    /**
     * Load a Lua script without caching (for testing or one-off scripts).
     */
    public static <T> RedisScript<T> loadNoCache(String classpath, Class<T> resultType) {
        String scriptText = readClasspath(classpath);
        return new DefaultRedisScript<>(scriptText, resultType);
    }

    /**
     * Clear the script cache. Mainly for testing.
     */
    public static void clearCache() {
        CACHE.clear();
    }

    private static String readClasspath(String classpath) {
        Resource resource = new ClassPathResource(classpath);
        if (!resource.exists()) {
            throw new IllegalArgumentException("Lua script not found: " + classpath);
        }
        try (InputStreamReader reader = new InputStreamReader(
                resource.getInputStream(), StandardCharsets.UTF_8)) {
            return FileCopyUtils.copyToString(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read Lua script: " + classpath, e);
        }
    }
}
