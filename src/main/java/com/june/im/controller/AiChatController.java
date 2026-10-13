package com.june.im.controller;

import com.june.im.common.exception.BizException;
import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.dto.AiChatDto;
import com.june.im.dto.query.AiPageQuery;
import com.june.im.service.AiChatService;
import com.june.im.vo.AiChatVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ai")
@Tag(name = "AI 对话相关接口")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class AiChatController {

    // 分步开发期间允许业务实现尚未注册，调用接口时给出明确提示。
    private final ObjectProvider<AiChatService> aiChatServiceProvider;

    @PostMapping("/chat")
    @Operation(summary = "发送 AI 消息并保存本轮对话")
    public Result<AiChatVo> chat(@Valid @RequestBody AiChatDto dto) {
        return Result.ok(getAiChatService().chat(dto));
    }

    @GetMapping("/sessions")
    @Operation(summary = "分页查询当前用户的 AI 会话")
    public Result<PageResult> listSessions(@Valid @ModelAttribute AiPageQuery query) {
        return Result.ok(getAiChatService().listSessions(query));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    @Operation(summary = "分页查询 AI 会话历史")
    public Result<PageResult> listMessages(@PathVariable Long sessionId,
                                         @Valid @ModelAttribute AiPageQuery query) {
        return Result.ok(getAiChatService().listMessages(sessionId, query));
    }

    private AiChatService getAiChatService() {
        AiChatService aiChatService = aiChatServiceProvider.getIfAvailable();
        if (aiChatService == null) {
            throw new BizException("AI对话服务尚未实现");
        }
        return aiChatService;
    }
}
