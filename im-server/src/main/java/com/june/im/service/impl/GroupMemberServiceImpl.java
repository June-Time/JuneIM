package com.june.im.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.CacheKey;
import com.june.im.common.constant.RoleConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.result.PageResult;
import com.june.im.dto.GroupMemberDeleteDto;
import com.june.im.dto.GroupMemberDto;
import com.june.im.dto.query.GroupMemberQuery;
import com.june.im.entity.GroupMember;
import com.june.im.mapper.GroupMemberMapper;
import com.june.im.mapper.UserMapper;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupService;
import com.june.im.vo.GroupMemberVo;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@CacheConfig(cacheNames = CacheKey.CACHE_GROUP_MEMBER)
@RequiredArgsConstructor
public class GroupMemberServiceImpl extends ServiceImpl<GroupMemberMapper, GroupMember> implements GroupMemberService {

    private final UserMapper userMapper;

    private final GroupService groupService;

    /**
     * 添加群成员
     *
     * @param groupMemberDto 群成员信息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @Caching(evict = {
            @CacheEvict(key = "'user_id_list:' + #groupMemberDto.groupId"),
            @CacheEvict(key = "'group_id_list:' + #groupMemberDto.userId"),
            @CacheEvict(key = "'is_member:' + #groupMemberDto.groupId + ':' + #groupMemberDto.userId")
    })
    public void insert(GroupMemberDto groupMemberDto) {
        Long userId = UserContext.getUserId();
        Long groupId = groupMemberDto.getGroupId();


        if (!groupService.isOwner(groupId, userId)){
            throw new BizException("只有群主有相关权限添加群成员");
        }

        String nickname = userMapper.selectById(groupMemberDto.getUserId()).getNickname();

        GroupMember groupMember = new GroupMember();
        BeanUtils.copyProperties(groupMemberDto, groupMember);
        groupMember.setRole(RoleConstant.ROLE_GROUP_MEMBER);
        groupMember.setGroupNickname(nickname);
        groupMember.setCreateTime(LocalDateTime.now());

        this.save(groupMember);

        groupService.increaseMemberCount(userId, groupId);
    }

    /**
     * 获取群成员列表
     *
     * @param groupMemberQuery 群成员查询参数
     * @return
     */
    @Override
    public PageResult list(GroupMemberQuery groupMemberQuery) {
        Long groupId = groupMemberQuery.getGroupId();
        int pageNum = groupMemberQuery.getPageNum();
        int pageSize = groupMemberQuery.getPageSize();

        boolean exist = isMember(groupId, UserContext.getUserId());

        if (!exist){
            throw new BizException("您不是该群成员，无权限查看");
        }

        Page<GroupMember> page = new Page<>(pageNum, pageSize);
        Page<GroupMember> groupMemberPage = lambdaQuery()
                .eq(GroupMember::getGroupId, groupId)
                .page(page);

        List<GroupMemberVo> groupMemberVoList = BeanUtil.copyToList(groupMemberPage.getRecords(), GroupMemberVo.class);

        return new PageResult(groupMemberPage.getTotal(), groupMemberVoList);
    }

    /**
     * 删除群成员
     *
     * @param groupId 群组id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long groupId) {
        Long userId = UserContext.getUserId();

        GroupMemberService proxy = (GroupMemberService) AopContext.currentProxy();

        proxy.unbind(userId, groupId);

        groupService.decreaseMemberCount(userId, groupId);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(key = "'user_id_list:' + #groupId"),
            @CacheEvict(key = "'group_id_list:' + #userId"),
            @CacheEvict(key = "'is_member:' + #groupId + ':' + #userId")
    })
    public void unbind(Long userId, Long groupId){
        lambdaUpdate().eq(GroupMember::getUserId, userId)
                .eq(GroupMember::getGroupId, groupId)
                .remove();
    }

    /**
     * 群主删除群成员
     *
     * @param groupMemberDeleteDto 群成员删除参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @Caching(evict = {
            @CacheEvict(key = "'user_id_list:' + #groupMemberDeleteDto.groupId"),
            @CacheEvict(key = "'group_id_list:' + #groupMemberDeleteDto.kickedUserId"),
            @CacheEvict(key = "'is_member:' + #groupMemberDeleteDto.groupId + ':' + #groupMemberDeleteDto.kickedUserId")
    })
    public void deleteByOwner(GroupMemberDeleteDto groupMemberDeleteDto) {
        Long userId = UserContext.getUserId();
        Long groupId = groupMemberDeleteDto.getGroupId();
        Long kickedUserId = groupMemberDeleteDto.getKickedUserId();

        if (!groupService.isOwner(groupId, userId)){
            throw new BizException("只有群主有相关权限踢群成员");
        }

        lambdaUpdate().eq(GroupMember::getUserId, kickedUserId)
                .eq(GroupMember::getGroupId, groupId)
                .remove();

        groupService.decreaseMemberCount(userId, groupId);
    }

    /**
     * 通过群组id获取群成员用户id列表
     *
     * @param groupId 群组id
     * @return 群成员用户id列表
     */
    @Override
    @Cacheable(key = "'user_id_list:' + #groupId")
    public List<Long> getUserIdList(Long groupId) {
        List<Long> userIdList = lambdaQuery().eq(GroupMember::getGroupId, groupId)
                .select(GroupMember::getUserId)
                .list()
                .stream()
                .map(GroupMember::getUserId)
                .collect(Collectors.toList());

        return userIdList;
    }

    /**
     * 通过用户id获取群组id列表
     *
     * @param userId 用户id
     * @return
     */
    @Override
    @Cacheable(key = "'group_id_list:' + #userId")
    public List<Long> getGroupIdList(Long userId){
        List<Long> groupIdList = lambdaQuery().eq(GroupMember::getUserId, userId)
                .select(GroupMember::getGroupId)
                .list()
                .stream()
                .map(GroupMember::getGroupId)
                .collect(Collectors.toList());

        return groupIdList;
    }

    @Override
    public PageResult listByUserId(int pageNum, int pageSize) {
        Long userId = UserContext.getUserId();

        Page<GroupMember> page = new Page<>(pageNum, pageSize);

        Page<GroupMember> groupMemberVoPage = lambdaQuery()
                .eq(GroupMember::getUserId, userId)
                .page(page);

        List<GroupMemberVo> groupMemberVoList = BeanUtil.copyToList(groupMemberVoPage.getRecords(), GroupMemberVo.class);

        return new PageResult(groupMemberVoPage.getTotal(), groupMemberVoList);
    }

    @Override
    @Cacheable(key = "'is_member:' + #groupId + ':' + #userId")
    public boolean isMember(Long groupId, Long userId) {
        return exists(Wrappers.<GroupMember>lambdaQuery()
                .eq(GroupMember::getGroupId, groupId)
                .eq(GroupMember::getUserId, userId));
    }

}
