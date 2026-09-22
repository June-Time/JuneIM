package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.common.result.PageResult;
import com.june.im.entity.Friend;

public interface FriendService extends IService<Friend> {
    PageResult list(int pageNum, int pageSize);

    void delete(Long friendId);

    boolean isFriend(Long userId, Long friendId);

    void bind(Long userId, Long friendId);

    void unbind(Long userId, Long friendId);
}
