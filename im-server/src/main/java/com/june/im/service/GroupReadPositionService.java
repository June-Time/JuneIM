package com.june.im.service;

import com.june.im.common.constant.RedisKey;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GroupReadPositionService {

    private static final DefaultRedisScript<String> ADVANCE_POSITION = new DefaultRedisScript<>("""
            local current = redis.call('HGET', KEYS[1], ARGV[1])
            local candidate = ARGV[2]
            if not current or #candidate > #current or
                (#candidate == #current and candidate > current) then
                redis.call('HSET', KEYS[1], ARGV[1], candidate)
                return candidate
            end
            return current
            """, String.class);

    private final StringRedisTemplate stringRedisTemplate;

    public long get(Long groupId, Long userId) {
        String position = stringRedisTemplate.<String, String>opsForHash()
                .get(RedisKey.GROUP_MESSAGE_READ_POSITION + groupId, userId.toString());
        return position == null ? 0 : Long.parseLong(position);
    }

    /** ID 以正整数十进制字符串比较，整个更新在 Redis 内原子完成。 */
    public void advance(Long groupId, Long userId, Long messageId) {
        stringRedisTemplate.execute(ADVANCE_POSITION,
                List.of(RedisKey.GROUP_MESSAGE_READ_POSITION + groupId),
                userId.toString(), messageId.toString());
    }
}
