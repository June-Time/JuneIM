package com.june.im.common.exception.handler;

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
    public Result BizExceptionHandler(BizException e) {
        log.error("BizException: {}", e.getMessage());

        return Result.error( e.getMessage());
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
}
