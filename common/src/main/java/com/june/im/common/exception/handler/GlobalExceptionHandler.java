package com.june.im.common.exception.handler;

import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler
    public Result<Void> BizExceptionHandler(BizException e) {
        log.warn("业务异常, reason = {}", e.getMessage());

        return Result.error(e.getMessage());
    }

    @ExceptionHandler(BindException.class)
    public Result<Void> bindExceptionHandler(BindException e) {
        ObjectError error = e.getBindingResult().getAllErrors().stream().findFirst().orElse(null);
        String message = "请求参数错误";
        if (error instanceof FieldError fieldError && fieldError.isBindingFailure()) {
            message = "请求参数格式错误";
        } else if (error != null && error.getDefaultMessage() != null) {
            message = error.getDefaultMessage();
        }
        log.warn("请求参数校验失败: {}", message);
        return Result.error(message);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> exceptionHandler(Exception e) {
        // 不输出异常正文或堆栈，避免供应方响应、SQL 参数等进入日志。
        log.error("系统异常，userId = {}, exceptionType = {}", UserContext.getUserId(), e.getClass().getName());
        return Result.error("系统异常，请稍后重试");
    }
}
