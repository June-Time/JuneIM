package com.june.im.service;

import com.june.im.common.result.PageResult;
import com.june.im.dto.AiChatDto;
import com.june.im.dto.query.AiPageQuery;
import com.june.im.entity.AiMessage;
import com.june.im.entity.AiSession;
import com.june.im.vo.AiChatVo;

/**
 * AI 对话与会话历史业务接口。
 */
public interface AiChatService {

    /**
     * 同步生成回复，成对保存本轮用户消息和 AI 回复后返回。
     */
    AiChatVo chat(AiChatDto dto);

    /**
     * 内部持久化方法：模型调用成功后通过 Spring 代理进入事务，成对保存本轮消息。
     * 用户 ID 与会话由可信业务代码传入；session 为 null 时新建会话。
     */
    AiChatVo saveChat(AiSession session, Long userId, AiMessage userMessage, AiMessage assistantMessage);

    /**
     * 分页查询当前用户的会话，按最近成功回复时间和 ID 倒序排列。
     */
    PageResult listSessions(AiPageQuery query);

    /**
     * 校验会话归属后分页查询历史消息，按消息 ID 倒序排列。
     */
    PageResult listMessages(Long sessionId, AiPageQuery query);
}
