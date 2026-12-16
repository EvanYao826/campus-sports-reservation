-- 迟到的投递结果不能覆盖新验证码或解除后续请求的冷却限制。
-- 键为冷却记录、验证码记录。失败时只传请求编号，成功时另传会话摘要、验证码摘要和有效秒数。
if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
if #ARGV == 1 then
    redis.call('DEL', KEYS[1])
else
    redis.call('HSET', KEYS[2], 'session', ARGV[2], 'code', ARGV[3], 'attempts', 0)
    redis.call('EXPIRE', KEYS[2], ARGV[4])
end
return 1
