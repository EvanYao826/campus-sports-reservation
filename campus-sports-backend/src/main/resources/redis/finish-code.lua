-- A slow or failed delivery must never overwrite or unlock a newer request.
-- KEYS: recipient cooldown, challenge. ARGV: delivery ID [, session MAC, code MAC, TTL].
if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
if #ARGV == 1 then
    redis.call('DEL', KEYS[1])
else
    redis.call('HSET', KEYS[2], 'session', ARGV[2], 'code', ARGV[3], 'attempts', 0)
    redis.call('EXPIRE', KEYS[2], ARGV[4])
end
return 1
