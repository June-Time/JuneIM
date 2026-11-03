package com.june.im.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.CacheKey;
import com.june.im.common.constant.RedisKey;
import com.june.im.common.context.UserContext;
import com.june.im.common.result.PageResult;
import com.june.im.entity.Friend;
import com.june.im.mapper.FriendMapper;
import com.june.im.service.FriendService;
import com.june.im.vo.FriendVo;
import org.springframework.aop.framework.AopContext;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@CacheConfig(cacheNames = CacheKey.CACHE_FRIEND)
public class FriendServiceImpl extends ServiceImpl<FriendMapper, Friend> implements FriendService {

    /**
     * 获取好友列表
     *
     * @param pageNum 页码
     * @param pageSize 每页大小
     * @return
     */
    @Override
    public PageResult list(int pageNum, int pageSize) {
        Long userId = UserContext.getUserId();

        Page<Friend> page = new Page<>(pageNum, pageSize);

        Page<Friend> friendPage = lambdaQuery().eq(Friend::getUserId, userId)
                .orderByDesc(Friend::getCreateTime)
                .page(page);

        List<FriendVo> friendVoList = BeanUtil.copyToList(friendPage.getRecords(), FriendVo.class);

        return new PageResult(friendPage.getTotal(), friendVoList);
    }

    /**
     * 删除好友
     *
     * @param friendId 好友ID
     */
    @Override
    public void delete(Long friendId) {
        Long userId = UserContext.getUserId();

        // 双向删除好友
        FriendService proxy = (FriendService) AopContext.currentProxy();

        proxy.unbind(userId, friendId);

        proxy.unbind(friendId, userId);
    }

    /*
     * 判断是否是好友
     *
     * @param userId 用户ID
     * @param friendId 好友ID
     */
    @Override
    @Cacheable(key = "#userId + ':' + #friendId")
    public boolean isFriend(Long userId, Long friendId) {
        boolean flag = lambdaQuery().eq(Friend::getUserId, userId)
                .eq(Friend::getFriendId, friendId)
                .exists();

        return flag;
    }

    @Override
    @CacheEvict(key = "#userId + ':' + #friendId")
    public void bind(Long userId, Long friendId){
        Friend friend = Friend.builder()
                .userId(userId)
                .friendId(friendId)
                .createTime(LocalDateTime.now())
                .build();

        save(friend);
    }

    @Override
    @CacheEvict(key = "#userId + ':' + #friendId")
    public void unbind(Long userId, Long friendId) {
        lambdaUpdate().eq(Friend::getUserId, userId)
                .eq(Friend::getFriendId, friendId)
                .set(Friend::getCreateTime, LocalDateTime.now())
                .remove();
    }
}
