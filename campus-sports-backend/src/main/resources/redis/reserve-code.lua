-- KEYS: recipient cooldown, IP sliding window, previous challenge.
-- ARGV: unique delivery ID, cooldown seconds, window seconds, max sends.
if redis.call('EXISTS', KEYS[1]) == 1 then return 1 end

local clock = redis.call('TIME')
local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now - tonumber(ARGV[3]) * 1000)
if redis.call('ZCARD', KEYS[2]) >= tonumber(ARGV[4]) then return 2 end

redis.call('ZADD', KEYS[2], now, ARGV[1])
redis.call('EXPIRE', KEYS[2], ARGV[3])
redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])
redis.call('DEL', KEYS[3])
return 0
