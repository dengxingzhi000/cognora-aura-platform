-- KEYS[1] = live:like:total:{tenant}:{room}
-- ARGV[1] = delta
-- ARGV[2] = ttlSeconds (86400)
-- 返回：INCRBY 之后的总数
local total = redis.call('INCRBY', KEYS[1], ARGV[1])
if total == tonumber(ARGV[1]) then
    redis.call('EXPIRE', KEYS[1], ARGV[2])
end
return total
