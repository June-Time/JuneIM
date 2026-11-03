package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.common.result.PageResult;
import com.june.im.dto.GroupDto;
import com.june.im.dto.GroupUpdateDto;
import com.june.im.entity.Group;
import com.june.im.vo.GroupVo;
import jakarta.validation.Valid;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;

import java.util.List;

public interface GroupService extends IService<Group> {
    void insert(@Valid GroupDto groupDto);

    GroupVo getById(Long groupId);

    /**
     * 按完整群名查询当前用户已加入的群组，ID 倒序最多10条。
     */
    List<GroupVo> getJoinedGroupsByName(String groupName);

    /**
     * 按群名关键词查询当前用户已加入的群组，ID 倒序最多10条。
     */
    List<GroupVo> searchJoinedGroups(String keyword);

    void update(@Valid GroupUpdateDto groupUpdateDto);

    void delete(Long groupId);

    void increaseMemberCount(Long userId, Long groupId);

    void decreaseMemberCount(Long userId, Long groupId);

    boolean isOwner(Long groupId, Long userId);

    PageResult list(int pageNum, int pageSize);
}
