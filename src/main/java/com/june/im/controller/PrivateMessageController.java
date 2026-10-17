package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.entity.PrivateMessage;
import com.june.im.service.PrivateMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/message/private")
@Tag(name = "私聊相关接口")
@RequiredArgsConstructor
public class PrivateMessageController {

    private final PrivateMessageService privateMessageService;

    @PostMapping
    @Operation(summary = "发送私聊消息")
    public Result send(@Valid @RequestBody PrivateMessageDto privateMessageDto){
        privateMessageService.send(privateMessageDto);
        return Result.ok();
    }

    @PostMapping("/offline")
    @Operation(summary = "获取离线私聊消息")
    public Result<Map<Long, List<PrivateMessage>>> sendOfflineMessage(LocalDateTime lastTime){
        Map<Long, List<PrivateMessage>> privateMessageMap = privateMessageService.sendOfflineMessage(lastTime);

        return Result.ok(privateMessageMap);
    }

    @PostMapping("/read")
    @Operation(summary = "标记私聊消息已读")
    public Result read(Long friendId){
        privateMessageService.read(friendId);

        return Result.ok();
    }
}
