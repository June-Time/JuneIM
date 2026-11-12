package com.june.im.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.june.im.common.constant.StatusConstant;
import com.june.im.common.constant.TokenConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.JwtUtil;
import com.june.im.common.util.PasswordUtil;
import com.june.im.dto.LoginDto;
import com.june.im.dto.RefreshDto;
import com.june.im.dto.RegisterDto;
import com.june.im.entity.User;
import com.june.im.mapper.UserMapper;
import com.june.im.netty.route.NodeMessageRouter;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import com.june.im.service.LoginService;
import com.june.im.vo.LoginVo;
import com.june.im.vo.RefreshVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoginServiceImpl implements LoginService {

    private final UserMapper userMapper;

    private final JwtUtil jwtUtil;

    private final UserRouteService userRouteService;

    private final NodeMessageRouter nodeMessageRouter;

    /**
     * 登录
     *
     * @param loginDto 用户登录信息
     */
    @Override
    public LoginVo login(LoginDto loginDto) {
        String username = loginDto.getUsername();
        String rawPassword = loginDto.getPassword();

        // 查询用户
        LambdaQueryWrapper<User> wrapper = Wrappers.<User>lambdaQuery()
                .eq(User::getUsername, username);

        User user = userMapper.selectOne(wrapper);

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        // 验证密码
        String encodedPassword = user.getPassword();
        if (!PasswordUtil.matches(rawPassword, encodedPassword)) {
            throw new BizException(ErrorConstant.USER_PASSWORD_ERROR);
        }

        Long userId = user.getId();
        String accessToken = jwtUtil.generateToken(userId, TokenConstant.ACCESS_TOKEN_EXPIRE);
        String refreshToken = jwtUtil.generateToken(userId, TokenConstant.REFRESH_TOKEN_EXPIRE);
        LoginVo loginVo = LoginVo.builder()
                .userId(userId)
                .username(username)
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .build();

        log.info("用户登录成功, userId = {}, username = {}", userId, username);

        return loginVo;
    }

    /**
     * 注册
     *
     * @param registerDto 用户注册信息
     */
    @Override
    public LoginVo register(RegisterDto registerDto) {
        // 判断用户名是否存在
        LambdaQueryWrapper<User> wrapper = Wrappers.<User>lambdaQuery()
                .eq(User::getUsername, registerDto.getUsername());

        User existUser = userMapper.selectOne(wrapper);

        if (existUser != null) {
            throw new BizException(ErrorConstant.USERNAME_EXIST);
        }

        LocalDateTime now = LocalDateTime.now();
        User user = new User();
        BeanUtils.copyProperties(registerDto, user);
        user.setPassword(PasswordUtil.encode(user.getPassword()));
        user.setStatus(StatusConstant.USER_STATUS_NORMAL);
        user.setCreateTime(now);
        user.setUpdateTime(now);

        userMapper.insert(user);

        Long userId = user.getId();
        String username = user.getUsername();
        String accessToken = jwtUtil.generateToken(userId, TokenConstant.ACCESS_TOKEN_EXPIRE);
        String refreshToken = jwtUtil.generateToken(userId, TokenConstant.REFRESH_TOKEN_EXPIRE);
        LoginVo loginVo = LoginVo.builder()
                .userId(userId)
                .username(username)
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .build();

        log.info("用户注册成功, userId = {}, username = {}", userId, username);

        return loginVo;
    }

    /**
     * 登出
     */
    @Override
    public void logout() {
        Long userId = UserContext.getUserId();

        UserRoute route = userRouteService.find(userId);
        if (route != null) {
            userRouteService.remove(userId, route);
            nodeMessageRouter.closeConnection(userId, route);
        }

        log.info("用户登出成功, userId = {}", userId);
    }

    /**
     * 刷新令牌
     *
     * @param refreshDto 刷新令牌信息
     */

    @Override
    public RefreshVo refresh(RefreshDto refreshDto) {
        // 验证refreshToken
        String refreshToken = refreshDto.getRefreshToken();

        if (jwtUtil.isTokenExpired(refreshToken)){
            throw new BizException(ErrorConstant.TOKEN_EXPIRED);
        }

        Long userId = jwtUtil.getUserId(refreshToken);

        User user = userMapper.selectById(userId);

        if (user == null) {
            throw new BizException(ErrorConstant.USER_NOT_EXIST);
        }

        String accessToken = jwtUtil.generateToken(userId, TokenConstant.ACCESS_TOKEN_EXPIRE);
        String newRefreshToken = jwtUtil.generateToken(userId, TokenConstant.REFRESH_TOKEN_EXPIRE);
        RefreshVo refreshVo = RefreshVo.builder()
                .accessToken(accessToken)
                .refreshToken(newRefreshToken)
                .build();

        log.info("刷新token成功, userId = {}", userId);

        return refreshVo;
    }

}
