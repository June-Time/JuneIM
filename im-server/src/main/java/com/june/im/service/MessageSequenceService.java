package com.june.im.service;

import com.june.im.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class MessageSequenceService {

    private final RedissonClient redissonClient;
    private final StringRedisTemplate redisTemplate;

    public static String privateConvKey(Long userId, Long friendId) {
        return Math.min(userId, friendId) + "_" + Math.max(userId, friendId);
    }

    public RLock lock(String key) {
        RLock lock = redissonClient.getLock(key);
        try {
            // 不指定 leaseTime，使用 watchdog 持续续期到事务结束。
            if (!lock.tryLock(5, TimeUnit.SECONDS)) {
                throw new BizException("消息发送繁忙，请稍后重试");
            }
            return lock;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("消息发送已中断");
        }
    }

    /** 调用方必须持有对应会话锁，并在新事务中读取 committedMaxSeq。 */
    public long nextSeq(String key, long committedMaxSeq) {
        long seq = redisTemplate.opsForValue().increment(key);
        if (seq <= committedMaxSeq) {
            redisTemplate.opsForValue().set(key, Long.toString(committedMaxSeq));
            seq = redisTemplate.opsForValue().increment(key);
        }
        return seq;
    }

    public void unlock(RLock lock) {
        try {
            lock.unlock();
        } catch (RuntimeException e) {
            // 事务已结束，释放失败不能掩盖原异常或把已提交的发送返回为失败。
            log.error("会话锁释放失败, key = {}, exceptionType = {}", lock.getName(), e.getClass().getName());
        }
    }
}
