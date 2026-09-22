package com.june.im.common.exception.handler;

import com.june.im.common.exception.BizException;
import com.june.im.common.result.Result;
import lombok.extern.slf4j.Slf4j;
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
}
