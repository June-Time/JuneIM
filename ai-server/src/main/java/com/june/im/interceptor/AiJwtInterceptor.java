package com.june.im.interceptor;

import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.JwtUtil;
import jakarta.annotation.Nullable;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * AI 服务只负责校验 IM 签发的 JWT，并把当前用户身份放入共享上下文。
 */
@Component
@RequiredArgsConstructor
public class AiJwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }

        String token = authorization.substring(7).strip();
        if (token.isEmpty()) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }
        if (jwtUtil.isTokenExpired(token)) {
            throw new BizException(ErrorConstant.TOKEN_EXPIRED);
        }

        UserContext.setUserId(jwtUtil.getUserId(token));
        UserContext.setToken(token);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, @Nullable Exception ex) {
        UserContext.clear();
    }
}
