-- KEYS[1] = live:chat:last:{tenant}:{room}:{user}  (最短间隔)
-- KEYS[2] = live:chat:rate:{tenant}:{room}:{user}  (每分钟窗口)
-- ARGV[1] = minIntervalMs
-- ARGV[2] = maxPerMinute
-- ARGV[3] = windowMs (60000)
-- 返回：1 允许；-1 超过每分钟上限；-2 发送过快
if redis.call('EXISTS', KEYS[1]) == 1 then
    return -2
end
local count = redis.call('INCR', KEYS[2])
if count == 1 then
    redis.call('PEXPIRE', KEYS[2], ARGV[3])
end
if count > tonumber(ARGV[2]) then
    return -1
end
redis.call('SET', KEYS[1], '1', 'PX', ARGV[1])
return 1
