package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.dto.PrivateConversationDto;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.dto.PrivateMessageReadDto;
import com.june.im.dto.PrivateMessageSyncDto;
import com.june.im.entity.PrivateMessage;
import com.june.im.service.PrivateMessageService;
import com.june.im.vo.MessageSyncVo;
import com.june.im.vo.PrivateMessageStateVo;
import com.june.im.vo.PrivateMessageVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/message/private")
@Tag(name = "私聊消息相关接口")
@RequiredArgsConstructor
public class PrivateMessageController {

    private final PrivateMessageService privateMessageService;

    @PostMapping
    @Operation(summary = "保存私聊消息并等待发布")
    public Result<PrivateMessage> send(@Valid @RequestBody PrivateMessageDto dto) {
        return Result.ok(privateMessageService.send(dto));
    }

    @PostMapping("/sync")
    @Operation(summary = "按序号分页同步最近30天的私聊消息")
    public Result<MessageSyncVo<PrivateMessageVo>> sync(@Valid @RequestBody PrivateMessageSyncDto dto) {
        return Result.ok(privateMessageService.sync(dto));
    }

    @PostMapping("/read")
    @Operation(summary = "标记明确消息边界内的私聊消息已读")
    public Result<PrivateMessageStateVo> read(@Valid @RequestBody PrivateMessageReadDto dto) {
        return Result.ok(privateMessageService.read(dto));
    }

    @PostMapping("/state")
    @Operation(summary = "查询私聊会话的消息位置和阅读状态")
    public Result<PrivateMessageStateVo> state(@Valid @RequestBody PrivateConversationDto dto) {
        return Result.ok(privateMessageService.state(dto.getFriendId()));
    }
}
