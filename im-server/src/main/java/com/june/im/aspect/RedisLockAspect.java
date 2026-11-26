package com.june.im.aspect;

import com.june.im.annotation.RedisLock;
import com.june.im.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

@Aspect
@Component
@Order(0)
@Slf4j
@RequiredArgsConstructor
public class RedisLockAspect {

    private final RedissonClient redissonClient;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(redisLock)")
    public Object around(ProceedingJoinPoint joinPoint, RedisLock redisLock) throws Throwable {
        String lockKey = redisLock.prefixKey();
        if (!redisLock.key().isEmpty()) {
            Method method = AopUtils.getMostSpecificMethod(
                    ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
            MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                    joinPoint.getTarget(), method, joinPoint.getArgs(), parameterNameDiscoverer);
            lockKey += parser.parseExpression(redisLock.key()).getValue(context, String.class);
        }

        RLock lock = redissonClient.getLock(lockKey);
        try {
            // 两参数重载中的时间是真正的等待时间；省略租期，启用 watchdog 续期。
            if (!lock.tryLock(redisLock.waitTime(), redisLock.unit())) {
                throw new BizException("消息发送繁忙，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("消息发送已中断");
        }

        try {
            // 外层锁 + 内层 REQUIRES_NEW 事务：proceed 返回前已完成提交或回滚。
            return joinPoint.proceed();
        } finally {
            try {
                lock.unlock();
            } catch (RuntimeException e) {
                // 不将已提交的发送返回为失败，也不覆盖事务抛出的原异常。
                log.error("分布式锁释放失败, key = {}, exceptionType = {}", lockKey, e.getClass().getName());
            }
        }
    }
}
