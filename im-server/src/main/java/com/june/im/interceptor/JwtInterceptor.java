package com.june.im.interceptor;

import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.code.ErrorCode;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.JwtUtil;
import jakarta.annotation.Nullable;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 获取token
        String authorization = request.getHeader("Authorization");

        // 校验token
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }

        String token = authorization.substring(7);
        if (jwtUtil.isTokenExpired(token)) {
            throw new BizException(ErrorConstant.TOKEN_EXPIRED);
        }

        Long userId = jwtUtil.getUserId(token);

        // 存储用户id
        UserContext.setUserId(userId);
        UserContext.setToken(token);

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception ex) throws Exception {
        // 清除用户id
        UserContext.clear();
    }
}
