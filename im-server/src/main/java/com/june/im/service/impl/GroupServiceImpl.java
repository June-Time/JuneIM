package com.june.im.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.CacheKey;
import com.june.im.common.constant.RoleConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.result.PageResult;
import com.june.im.dto.GroupDto;
import com.june.im.dto.GroupUpdateDto;
import com.june.im.entity.Group;
import com.june.im.entity.GroupMember;
import com.june.im.mapper.GroupMapper;
import com.june.im.mapper.GroupMemberMapper;
import com.june.im.mapper.UserMapper;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupService;
import com.june.im.vo.GroupVo;
import jakarta.validation.Valid;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@CacheConfig(cacheNames = CacheKey.CACHE_GROUP_MEMBER)
public class GroupServiceImpl extends ServiceImpl<GroupMapper, Group> implements GroupService {

    private static final int SEARCH_LIMIT = 10;

    private final GroupMemberMapper groupMemberMapper;

    private final UserMapper userMapper;

    private final CacheManager cacheManager;

    private final GroupMemberService groupMemberService;

    // 在构造器参数上保留延迟注入，避免与 GroupMemberServiceImpl 形成构造器循环依赖。
    public GroupServiceImpl(GroupMemberMapper groupMemberMapper, UserMapper userMapper,
                            CacheManager cacheManager, @Lazy GroupMemberService groupMemberService) {
        this.groupMemberMapper = groupMemberMapper;
        this.userMapper = userMapper;
        this.cacheManager = cacheManager;
        this.groupMemberService = groupMemberService;
    }

    /**
     * 创建群组
     *
     * @param groupDto 群组信息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void insert(GroupDto groupDto) {
        Long userId = UserContext.getUserId();
        LocalDateTime now = LocalDateTime.now();

        Group group = new Group();
        BeanUtils.copyProperties(groupDto, group);
        group.setOwnerId(userId);
        group.setMemberCount(0);
        group.setCreateTime(now);

        this.save(group);

        // 向群组中添加群主
        String nickname = userMapper.selectById(userId).getNickname();
        GroupMember groupMember = GroupMember.builder()
                .groupId(group.getId())
                .userId(userId)
                .role(RoleConstant.ROLE_GROUP_OWNER)
                .groupNickname(nickname)
                .createTime(now)
                .build();

        groupMemberMapper.insert(groupMember);

        GroupService proxy = (GroupService) AopContext.currentProxy();

        proxy.increaseMemberCount(userId, group.getId());
    }

    /**
     * 获取群组信息
     *
     * @param groupId 群组ID
     * @return
     */
    @Override
    public GroupVo getById(Long groupId) {
        Group group = lambdaQuery().eq(Group::getId, groupId).one();

        if (group == null){
            throw new BizException("群组不存在");
        }

        GroupVo groupVo = new GroupVo();
        BeanUtils.copyProperties(group, groupVo);

        return groupVo;
    }

    @Override
    public List<GroupVo> getJoinedGroupsByName(String groupName) {
        List<Long> groupIds = getCurrentUserGroupIds();
        if (groupIds.isEmpty()) {
            return List.of();
        }
        Page<Group> page = lambdaQuery()
                .in(Group::getId, groupIds)
                .eq(Group::getGroupName, groupName)
                .orderByDesc(Group::getId)
                .page(new Page<>(1, SEARCH_LIMIT, false));
        return BeanUtil.copyToList(page.getRecords(), GroupVo.class);
    }

    @Override
    public List<GroupVo> searchJoinedGroups(String keyword) {
        List<Long> groupIds = getCurrentUserGroupIds();
        if (groupIds.isEmpty()) {
            return List.of();
        }
        Page<Group> page = lambdaQuery()
                .in(Group::getId, groupIds)
                .like(Group::getGroupName, keyword)
                .orderByDesc(Group::getId)
                .page(new Page<>(1, SEARCH_LIMIT, false));
        return BeanUtil.copyToList(page.getRecords(), GroupVo.class);
    }

    /**
     * 直接读取当前成员关系，不通过缓存判断查询范围。
     */
    private List<Long> getCurrentUserGroupIds() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }
        return groupMemberMapper.selectList(Wrappers.<GroupMember>lambdaQuery()
                        .eq(GroupMember::getUserId, userId)
                        .select(GroupMember::getGroupId))
                .stream()
                .map(GroupMember::getGroupId)
                .toList();
    }

    /**
     * 修改群组信息
     *
     * @param groupUpdateDto 群组信息
     */
    @Override
    public void update(@Valid GroupUpdateDto groupUpdateDto) {
        Long userId = UserContext.getUserId();
        Long groupId = groupUpdateDto.getId();
        Group group = lambdaQuery().eq(Group::getId, groupId).one();

        if (group == null){
            throw new BizException("群组不存在");
        }
        if (!group.getOwnerId().equals(userId)) {
            throw new BizException("只有群主有相关权限修改群信息");
        }

        BeanUtils.copyProperties(groupUpdateDto, group);

        this.updateById(group);
    }

    /**
     * 删除群组
     *
     * @param groupId 群组ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(key = "'user_id_list:' + #groupId")
    public void delete(Long groupId) {
        Long userId = UserContext.getUserId();
        if (!isOwner(groupId, userId)){
            throw new BizException("只有群主有相关权限删除群");
        }

        // 解散时直接查库，确保每个实际成员的缓存都能被清理。
        List<Long> userIdList = groupMemberMapper.selectList(Wrappers.<GroupMember>lambdaQuery()
                        .select(GroupMember::getUserId)
                        .eq(GroupMember::getGroupId, groupId))
                .stream().map(GroupMember::getUserId).toList();

        this.removeById(groupId);

        // 删除群组成员
        LambdaQueryWrapper<GroupMember> wrapper = Wrappers
                .<GroupMember>lambdaQuery()
                .eq(GroupMember::getGroupId, groupId);

        groupMemberMapper.delete(wrapper);

        // 删除用户的群组缓存
        Cache cache = cacheManager.getCache(CacheKey.CACHE_GROUP_MEMBER);

        for (Long userId1 : userIdList) {
            cache.evict("group_id_list:" + userId1);
            cache.evict("is_member:" + groupId + ":" + userId1);
        }
    }

    /**
     * 群组人数加1
     *
     * @param groupId 群组ID
     */
    @Override
    @Caching(evict = {
            @CacheEvict(key = "'user_id_list:' + #groupId"),
            @CacheEvict(key = "'group_id_list:' + #userId"),
            @CacheEvict(key = "'is_member:' + #groupId + ':' + #userId")
    })
    public void increaseMemberCount(Long userId, Long groupId){
        lambdaUpdate().eq(Group::getId, groupId)
                .setSql("member_count = member_count + 1")
                .update();
    }

    /**
     * 群组人数减1
     *
     * @param groupId 群组ID
     */
    @Override
    @Caching(evict = {
            @CacheEvict(key = "'user_id_list:' + #groupId"),
            @CacheEvict(key = "'group_id_list:' + #userId")
    })
    public void decreaseMemberCount(Long userId, Long groupId){
        lambdaUpdate().eq(Group::getId, groupId)
                .gt(Group::getMemberCount, 0)
                .setSql("member_count = member_count - 1")
                .update();
    }

    /**
     * 判断用户是否是群主
     *
     * @param groupId 群组ID
     * @param userId 用户ID
     * @return
     */
    @Override
    public boolean isOwner(Long groupId, Long userId) {
        return lambdaQuery().eq(Group::getId, groupId)
                .eq(Group::getOwnerId, userId)
                .exists();
    }

    @Override
    public PageResult list(int pageNum, int pageSize) {
        Long userId = UserContext.getUserId();

        List<Long> groupIdList = groupMemberService.getGroupIdList(userId);

        Page<Group> page = new Page<>(pageNum, pageSize);
        Page<Group> groupPage = lambdaQuery()
                .in(Group::getId, groupIdList)
                .page(page);

        List<GroupVo> groupVoList = BeanUtil.copyToList(groupPage.getRecords(), GroupVo.class);

        return new PageResult(groupPage.getTotal(), groupVoList);
    }
}
