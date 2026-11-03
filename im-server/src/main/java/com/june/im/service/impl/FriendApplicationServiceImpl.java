package com.june.im.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.CacheKey;
import com.june.im.common.constant.RedisKey;
import com.june.im.common.constant.StatusConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.result.PageResult;
import com.june.im.dto.FriendApplicationDto;
import com.june.im.dto.FriendApplicationHandleDto;
import com.june.im.entity.Friend;
import com.june.im.entity.FriendApplication;
import com.june.im.mapper.FriendApplicationMapper;
import com.june.im.service.FriendApplicationService;
import com.june.im.service.FriendService;
import com.june.im.vo.FriendApplicationVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@CacheConfig(cacheNames = CacheKey.CACHE_FRIEND)
@RequiredArgsConstructor
public class FriendApplicationServiceImpl extends ServiceImpl<FriendApplicationMapper, FriendApplication> implements FriendApplicationService {

    private final FriendService friendService;

    /**
     * 申请添加好友
     *
     * @param friendApplicationDto 好友申请信息
     */
    @Override
    public void apply(FriendApplicationDto friendApplicationDto) {
        FriendApplication friendApplication = new FriendApplication();
        BeanUtils.copyProperties(friendApplicationDto, friendApplication);
        friendApplication.setApplicantId(UserContext.getUserId());
        friendApplication.setStatus(StatusConstant.FRIEND_APPLICATION_STATUS_WAIT);
        friendApplication.setIsRead(StatusConstant.FRIEND_APPLICATION_UNREAD);
        friendApplication.setCreateTime(LocalDateTime.now());

        this.save(friendApplication);
    }

    /**
     * 获取申请列表
     *
     * @param pageNum  页码
     * @param pageSize 每页大小
     * @return
     */
    @Override
    public PageResult applicationList(int pageNum, int pageSize) {
        Long userId = UserContext.getUserId();

        Page<FriendApplication> page = new Page<>(pageNum, pageSize);
        Page<FriendApplication> result = lambdaQuery()
                .eq(FriendApplication::getReceiverId, userId)
                .orderByDesc(FriendApplication::getCreateTime)
                .page(page);

        List<FriendApplicationVo> friendApplicationVoList = BeanUtil.copyToList(result.getRecords(), FriendApplicationVo.class);

        return new PageResult(result.getTotal(), friendApplicationVoList);
    }

    /**
     * 处理申请
     *
     * @param friendApplicationHandleDto 处理好友申请信息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(@Valid FriendApplicationHandleDto friendApplicationHandleDto) {
        Long userId = UserContext.getUserId();
        Long applicantId = friendApplicationHandleDto.getApplicantId();
        Integer status = friendApplicationHandleDto.getStatus();

        boolean exist = lambdaQuery().eq(FriendApplication::getApplicantId, applicantId)
                .eq(FriendApplication::getReceiverId, userId)
                .exists();

        if (!exist) {
            throw new BizException("好友申请不存在");
        }

        lambdaUpdate().eq(FriendApplication::getApplicantId, applicantId)
                .eq(FriendApplication::getReceiverId, userId)
                .set(FriendApplication::getStatus, status)
                .update();

        // 当同意好友申请时，添加好友
        if (status.equals(StatusConstant.FRIEND_APPLICATION_STATUS_ACCEPT)) {
            // 双向添加好友
            friendService.bind(userId, applicantId);

            friendService.bind(applicantId, userId);
        }
    }

    /**
     * 标记申请已读
     */
    @Override
    public void readApplication() {
        Long userId = UserContext.getUserId();

        lambdaUpdate().eq(FriendApplication::getReceiverId, userId)
                .eq(FriendApplication::getIsRead, StatusConstant.FRIEND_APPLICATION_UNREAD)
                .set(FriendApplication::getIsRead, StatusConstant.FRIEND_APPLICATION_READ)
                .update();
    }
}
