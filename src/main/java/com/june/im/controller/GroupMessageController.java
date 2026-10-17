package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.dto.GroupMessageDto;
import com.june.im.entity.GroupMessage;
import com.june.im.service.GroupMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/message/group")
@Tag(name = "群聊消息相关接口")
@RequiredArgsConstructor
public class GroupMessageController {

    private final GroupMessageService groupMessageService;

    @PostMapping
    @Operation(summary = "发送群聊消息")
    public Result send(@Valid @RequestBody GroupMessageDto groupMessageDto){
        groupMessageService.send(groupMessageDto);

        return Result.ok();
    }

    @PostMapping("/offline")
    @Operation(summary = "获取离线群聊消息")
    public Result<Map<Long, List<GroupMessage>>> sendOfflineMessage(LocalDateTime lastTime){
        Map<Long, List<GroupMessage>> groupMessageMap = groupMessageService.sendOfflineMessage(lastTime);

        return Result.ok(groupMessageMap);
    }

    @PostMapping("/read")
    @Operation(summary = "标记群聊消息已读")
    public Result read(Long groupId, LocalDateTime lastReadTime){
        groupMessageService.read(groupId, lastReadTime);

        return Result.ok();
    }
}
