package com.june.im.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/** 方法执行期间持有 Redis 分布式锁，锁切面先于事务切面执行。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RedisLock {

    /** 完整锁名为 prefixKey + key 的表达式结果，前缀自行包含分隔符。 */
    String prefixKey();

    /** SpEL 表达式，支持参数名、#p0、#a0；不填写时仅使用前缀。 */
    String key() default "";

    /** 最多等待多久获取锁，0 表示不等待；不作为锁的租期。 */
    long waitTime() default 5;

    TimeUnit unit() default TimeUnit.SECONDS;
}
