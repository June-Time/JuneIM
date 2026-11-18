package com.june.im.netty.route;

import com.june.im.common.constant.RedisKey;
import com.june.im.config.properties.NettyProperties;
import com.june.im.model.UserRoute;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserRouteService {
    private static final DefaultRedisScript<String> REGISTER = new DefaultRedisScript<>("""
            local previous = redis.call('GET', KEYS[1])
            redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])
            return previous
            """, String.class);
    private static final DefaultRedisScript<Long> REFRESH = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('EXPIRE', KEYS[1], ARGV[2])
            end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> REMOVE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final NettyProperties nettyProperties;

    public UserRoute register(Long userId, UserRoute route) {
        String key = RedisKey.USER_ROUTE + userId;
        String ttlSeconds = Integer.toString(nettyProperties.getRouting().getRouteTtlSeconds());
        String previous = stringRedisTemplate.execute(REGISTER, List.of(key), route.value(), ttlSeconds);
        return UserRoute.parse(previous);
    }

    public boolean refresh(Long userId, UserRoute route) {
        String key = RedisKey.USER_ROUTE + userId;
        String ttlSeconds = Integer.toString(nettyProperties.getRouting().getRouteTtlSeconds());
        Long refreshed = stringRedisTemplate.execute(REFRESH, List.of(key), route.value(), ttlSeconds);
        return Long.valueOf(1).equals(refreshed);
    }

    public boolean remove(Long userId, UserRoute route) {
        String key = RedisKey.USER_ROUTE + userId;
        Long removed = stringRedisTemplate.execute(REMOVE, List.of(key), route.value());
        return Long.valueOf(1).equals(removed);
    }

    public UserRoute find(Long userId) {
        String value = stringRedisTemplate.opsForValue().get(RedisKey.USER_ROUTE + userId);
        return UserRoute.parse(value);
    }

    public Map<Long, UserRoute> findAll(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctUserIds = new ArrayList<>(new LinkedHashSet<>(userIds));
        List<String> keys = new ArrayList<>();
        for (Long userId : distinctUserIds) {
            keys.add(RedisKey.USER_ROUTE + userId);
        }
        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
        Map<Long, UserRoute> currentRoutes = new LinkedHashMap<>();
        for (int i = 0; i < distinctUserIds.size(); i++) {
            UserRoute route = UserRoute.parse(values.get(i));
            if (route != null) {
                currentRoutes.put(distinctUserIds.get(i), route);
            }
        }
        return currentRoutes;
    }
}
