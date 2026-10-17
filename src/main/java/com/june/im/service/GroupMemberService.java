package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.common.result.PageResult;
import com.june.im.dto.GroupMemberDeleteDto;
import com.june.im.dto.GroupMemberDto;
import com.june.im.dto.query.GroupMemberQuery;
import com.june.im.entity.GroupMember;
import jakarta.validation.Valid;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;

import java.util.List;

public interface GroupMemberService extends IService<GroupMember> {
    void insert(@Valid GroupMemberDto groupMemberDto);

    PageResult list(@Valid GroupMemberQuery groupMemberQuery);

    void delete(Long groupId);

    void unbind(Long userId, Long groupId);

    void deleteByOwner(@Valid GroupMemberDeleteDto groupMemberDeleteDto);

    List<Long> getUserIdList(Long groupId);

    List<Long> getGroupIdList(Long userId);

    PageResult listByUserId(int pageNum, int pageSize);

    boolean isMember(Long groupId, Long userId);
}
