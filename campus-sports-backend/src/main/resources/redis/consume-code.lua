-- 键为验证码记录，参数依次为会话摘要、验证码摘要和最大尝试次数。
local challenge = redis.call('HMGET', KEYS[1], 'session', 'code')
if not challenge[1] or challenge[1] ~= ARGV[1] then return 0 end
if challenge[2] == ARGV[2] then
    redis.call('DEL', KEYS[1])
    return 1
end
-- 递增错误次数不会延长验证码的有效期。
if redis.call('HINCRBY', KEYS[1], 'attempts', 1) >= tonumber(ARGV[3]) then
    redis.call('DEL', KEYS[1])
    return -2
end
return -1
