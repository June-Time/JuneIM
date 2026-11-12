package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.dto.GroupConversationDto;
import com.june.im.dto.GroupMessageDto;
import com.june.im.dto.GroupMessageReadDto;
import com.june.im.dto.GroupMessageSyncDto;
import com.june.im.entity.GroupMessage;
import com.june.im.service.GroupMessageService;
import com.june.im.vo.GroupMessageVo;
import com.june.im.vo.GroupMessageStateVo;
import com.june.im.vo.MessageSyncVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/message/group")
@Tag(name = "群聊消息相关接口")
@RequiredArgsConstructor
public class GroupMessageController {

    private final GroupMessageService groupMessageService;

    @PostMapping
    @Operation(summary = "保存群聊消息并等待发布")
    public Result<GroupMessage> send(@Valid @RequestBody GroupMessageDto dto) {
        return Result.ok(groupMessageService.send(dto));
    }

    @PostMapping("/sync")
    @Operation(summary = "按序号分页同步最近30天的群聊消息")
    public Result<MessageSyncVo<GroupMessageVo>> sync(@Valid @RequestBody GroupMessageSyncDto dto) {
        return Result.ok(groupMessageService.sync(dto));
    }

    @PostMapping("/read")
    @Operation(summary = "标记明确消息边界内的群聊消息已读")
    public Result<GroupMessageStateVo> read(@Valid @RequestBody GroupMessageReadDto dto) {
        return Result.ok(groupMessageService.read(dto));
    }

    @PostMapping("/state")
    @Operation(summary = "查询群聊会话的消息位置和阅读状态")
    public Result<GroupMessageStateVo> state(@Valid @RequestBody GroupConversationDto dto) {
        return Result.ok(groupMessageService.state(dto.getGroupId()));
    }
}
