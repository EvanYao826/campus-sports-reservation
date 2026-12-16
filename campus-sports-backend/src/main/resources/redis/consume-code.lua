-- KEYS: challenge. ARGV: session MAC, code MAC, max attempts.
local challenge = redis.call('HMGET', KEYS[1], 'session', 'code')
if not challenge[1] or challenge[1] ~= ARGV[1] then return 0 end
if challenge[2] == ARGV[2] then
    redis.call('DEL', KEYS[1])
    return 1
end
-- Incrementing a hash field leaves its original expiration time untouched.
if redis.call('HINCRBY', KEYS[1], 'attempts', 1) >= tonumber(ARGV[3]) then
    redis.call('DEL', KEYS[1])
    return -2
end
return -1
