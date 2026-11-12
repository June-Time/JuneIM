package com.june.im.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MessageSequenceService {

    private final StringRedisTemplate stringRedisTemplate;

    public static String privateConvKey(Long userId, Long friendId) {
        return Math.min(userId, friendId) + "_" + Math.max(userId, friendId);
    }

    /** 调用方必须持有对应会话锁，并在新事务中读取 committedMaxSeq。 */
    public long nextSeq(String key, long committedMaxSeq) {
        long seq = stringRedisTemplate.opsForValue().increment(key);
        if (seq <= committedMaxSeq) {
            stringRedisTemplate.opsForValue().set(key, Long.toString(committedMaxSeq));
            seq = stringRedisTemplate.opsForValue().increment(key);
        }
        return seq;
    }

}
