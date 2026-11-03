package com.june.im.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.result.PageResult;
import com.june.im.common.util.PasswordUtil;
import com.june.im.dto.PasswordDto;
import com.june.im.dto.UserDto;
import com.june.im.entity.User;
import com.june.im.mapper.UserMapper;
import com.june.im.service.UserService;
import com.june.im.vo.UserVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final UserMapper userMapper;

    /**
     * 根据id查询用户信息
     *
     * @param id 用户id
     * @return
     */
    @Override
    public UserVo getById(Long id) {
        User user = userMapper.selectById(id);

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        return toUserVo(user);
    }

    /**
     * 更新用户信息
     *
     * @param userDto 用户信息
     */
    @Override
    public void update(UserDto userDto) {
        Long userId = UserContext.getUserId();
        LocalDateTime now = LocalDateTime.now();

        User user = new User();
        BeanUtils.copyProperties(userDto, user);
        user.setId(userId);
        user.setUpdateTime(now);

        userMapper.updateById(user);
    }

    /**
    * 修改用户密码
    *
    * @param passwordDto 新旧密码
    */
    @Override
    public void updatePassword(PasswordDto passwordDto) {
        Long userId = UserContext.getUserId();

        User user = userMapper.selectById(userId);

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        // 验证旧密码
        if (!PasswordUtil.matches(passwordDto.getOldPassword(), user.getPassword())) {
            throw new BizException(ErrorConstant.USER_OLDPASSWORD_ERROR);
        }

        // 验证新密码
        if (!passwordDto.getNewPassword().equals(passwordDto.getConfirmPassword())) {
            throw new BizException(ErrorConstant.USER_NEWPASSWORD_ERROR);
        }

        user.setPassword(PasswordUtil.encode(passwordDto.getNewPassword()));
        //TODO 修改user的字段
        user.setUpdateTime(LocalDateTime.now());

        log.info("修改密码成功, userId = {}", userId);

        userMapper.updateById(user);
    }

    /**
     * 获取当前用户信息
     */

    @Override
    public UserVo get() {
        Long userId = UserContext.getUserId();

        User user = userMapper.selectById(userId);

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        return toUserVo(user);
    }

    /**
     * 根据用户名查询用户信息
     *
     * @param username 用户名
     */
    @Override
    public UserVo getByUsername(String username) {
        User user = lambdaQuery().eq(User::getUsername, username).one();

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        return toUserVo(user);
    }

    @Override
    public PageResult getByName(String name, int pageNum, int pageSize) {
        if (name == null || name.isBlank()){
            throw new BizException("用户名或名称不能为空");
        }

        String keyword = name.strip();

        Page<User> page = new Page<>(pageNum, pageSize);
        Page<User> result = lambdaQuery()
                .like(User::getUsername, keyword)
                .or()
                .like(User::getNickname, keyword)
                .orderByDesc(User::getId)
                .page(page);

        List<UserVo> userVoList = result.getRecords()
                .stream()
                .map(this::toUserVo)
                .toList();

        return new PageResult(result.getTotal(), userVoList);
    }

    /**
     * 将用户实体转换为对外用户资料，避免暴露密码和账号状态等内部字段。
     */
    private UserVo toUserVo(User user) {
        UserVo userVo = new UserVo();
        BeanUtils.copyProperties(user, userVo);
        userVo.setUserId(user.getId());

        return userVo;
    }
}
