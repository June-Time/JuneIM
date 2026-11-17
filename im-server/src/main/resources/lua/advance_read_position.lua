-- 消息 ID 是正整数十进制字符串，按长度和字典序比较，避免 Lua 浮点数损失 Long 精度。
local current = redis.call('HGET', KEYS[1], ARGV[1])
local candidate = ARGV[2]
if not current or #candidate > #current or
    (#candidate == #current and candidate > current) then
    redis.call('HSET', KEYS[1], ARGV[1], candidate)
    return candidate
end
return current
