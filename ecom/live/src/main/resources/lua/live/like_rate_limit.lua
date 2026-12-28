-- KEYS[1] = live:like:rate:{tenant}:{room}:{user}
-- ARGV[1] = maxPerMinute
-- ARGV[2] = windowMs (60000)
-- 返回：-1 超限；>=1 本次计数
local count = redis.call('INCR', KEYS[1])
if count == 1 then
    redis.call('PEXPIRE', KEYS[1], ARGV[2])
end
if count > tonumber(ARGV[1]) then
    return -1
end
return count
