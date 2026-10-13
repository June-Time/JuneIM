package com.june.im.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.june.im.ai.service.AgentService;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.result.PageResult;
import com.june.im.dto.AiChatDto;
import com.june.im.dto.query.AiPageQuery;
import com.june.im.entity.AiMessage;
import com.june.im.entity.AiSession;
import com.june.im.mapper.AiMessageMapper;
import com.june.im.mapper.AiSessionMapper;
import com.june.im.service.AiChatService;
import com.june.im.vo.AiChatVo;
import com.june.im.vo.AiMessageVo;
import com.june.im.vo.AiSessionVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.framework.AopContext;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * AI 对话业务：用户会话隔离、同步模型调用与原始历史保存。
 */
@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class AiChatServiceImpl implements AiChatService {

    private static final int TITLE_CHARACTER_LIMIT = 32;

    private final AiSessionMapper aiSessionMapper;
    private final AiMessageMapper aiMessageMapper;
    private final AgentService agentService;

    @Override
    public AiChatVo chat(AiChatDto dto) {
        LocalDateTime userMessageTime = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        Long userId = getCurrentUserId();
        Long sessionId = dto.getSessionId();

        try {
            AiSession session = sessionId == null ? null : getOwnedSession(sessionId, userId);
            ChatResponse response = agentService.chat(new Prompt(dto.getContent()));
            String reply = getReplyContent(response);
            LocalDateTime assistantMessageTime = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

            AiMessage userMessage = createMessage(MessageType.USER.getValue(), dto.getContent(), userMessageTime);
            AiMessage assistantMessage = createMessage(MessageType.ASSISTANT.getValue(), reply, assistantMessageTime);

            // 模型请求结束后才开启事务，数据库提交后再返回对话结果。
            AiChatService proxy = (AiChatService) AopContext.currentProxy();
            AiChatVo result = proxy.saveChat(session, userId, userMessage, assistantMessage);

            log.info("AI对话保存成功，userId = {}, sessionId = {}, userMessageId = {}, assistantMessageId = {}",
                    userId, result.getSessionId(), userMessage.getId(), assistantMessage.getId());
            return result;
        } catch (BizException exception) {
            log.warn("AI对话失败，userId = {}, sessionId = {}", userId, sessionId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("AI对话处理失败，userId = {}, sessionId = {}", userId, sessionId);
            throw new BizException("AI对话处理失败，请稍后重试");
        }
    }

    @Override
    public PageResult listSessions(AiPageQuery query) {
        Long userId = getCurrentUserId();
        try {
            Page<AiSession> page = aiSessionMapper.selectPage(
                    new Page<>(query.getPageNum(), query.getPageSize()),
                    new LambdaQueryWrapper<AiSession>()
                            .eq(AiSession::getUserId, userId)
                            .orderByDesc(AiSession::getUpdateTime, AiSession::getId));

            List<AiSessionVo> sessions = page.getRecords().stream().map(this::toSessionVo).toList();
            log.info("AI会话列表查询成功，userId = {}, pageNum = {}, pageSize = {}",
                    userId, query.getPageNum(), query.getPageSize());
            return new PageResult(page.getTotal(), sessions);
        } catch (RuntimeException exception) {
            log.error("AI会话列表查询失败，userId = {}", userId);
            throw new BizException("AI会话列表查询失败，请稍后重试");
        }
    }

    @Override
    public PageResult listMessages(Long sessionId, AiPageQuery query) {
        Long userId = getCurrentUserId();
        try {
            // 查询消息前校验会话归属，防止跨用户读取历史。
            if (!isOwnedSession(sessionId, userId)) {
                throw new BizException("会话不存在或无权访问");
            }

            Page<AiMessage> page = aiMessageMapper.selectPage(
                    new Page<>(query.getPageNum(), query.getPageSize()),
                    new LambdaQueryWrapper<AiMessage>()
                            .eq(AiMessage::getSessionId, sessionId)
                            .orderByDesc(AiMessage::getId));

            List<AiMessageVo> messages = page.getRecords().stream().map(this::toMessageVo).toList();
            log.info("AI会话历史查询成功，userId = {}, sessionId = {}, pageNum = {}, pageSize = {}",
                    userId, sessionId, query.getPageNum(), query.getPageSize());
            return new PageResult(page.getTotal(), messages);
        } catch (BizException exception) {
            log.warn("AI会话历史查询失败，userId = {}, sessionId = {}", userId, sessionId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("AI会话历史查询失败，userId = {}, sessionId = {}", userId, sessionId);
            throw new BizException("AI会话历史查询失败，请稍后重试");
        }
    }

    private Long getCurrentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }
        return userId;
    }

    private AiSession getOwnedSession(Long sessionId, Long userId) {
        AiSession session = aiSessionMapper.selectOne(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getUserId, userId));
        if (session == null) {
            throw new BizException("会话不存在或无权访问");
        }
        return session;
    }

    private boolean isOwnedSession(Long sessionId, Long userId) {
        return aiSessionMapper.exists(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getId, sessionId)
                .eq(AiSession::getUserId, userId));
    }

    private String getReplyContent(ChatResponse response) {
        String content = null;
        if (response != null && response.getResult() != null && response.getResult().getOutput() != null) {
            content = response.getResult().getOutput().getText();
        }
        if (!StringUtils.hasText(content)) {
            throw new BizException("AI模型未返回有效回复，请稍后重试");
        }
        return content;
    }

    private AiMessage createMessage(String role, String content, LocalDateTime createTime) {
        AiMessage message = new AiMessage();
        message.setRole(role);
        message.setContent(content);
        message.setCreateTime(createTime);
        return message;
    }

    /**
     * 通过 Spring 代理调用，任何写入失败均回滚整轮。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiChatVo saveChat(AiSession session, Long userId, AiMessage userMessage, AiMessage assistantMessage) {
        boolean newSession = session == null;
        if (newSession) {
            session = new AiSession();
            session.setUserId(userId);
            session.setTitle(createTitle(userMessage.getContent()));
            session.setCreateTime(userMessage.getCreateTime());
            session.setUpdateTime(assistantMessage.getCreateTime());
            if (aiSessionMapper.insert(session) != 1) {
                throw new BizException("AI对话保存失败，请稍后重试");
            }
        }

        userMessage.setSessionId(session.getId());
        assistantMessage.setSessionId(session.getId());
        if (aiMessageMapper.insert(userMessage) != 1 || aiMessageMapper.insert(assistantMessage) != 1) {
            throw new BizException("AI对话保存失败，请稍后重试");
        }

        if (!newSession && aiSessionMapper.update(null, new LambdaUpdateWrapper<AiSession>()
                .eq(AiSession::getId, session.getId())
                .eq(AiSession::getUserId, userId)
                .set(AiSession::getUpdateTime, assistantMessage.getCreateTime())) != 1) {
            throw new BizException("AI对话保存失败，请稍后重试");
        }

        AiChatVo result = new AiChatVo();
        result.setSessionId(session.getId());
        result.setUserMessage(toMessageVo(userMessage));
        result.setAssistantMessage(toMessageVo(assistantMessage));
        return result;
    }

    private String createTitle(String content) {
        String title = content.replaceAll("\\R", " ").strip();
        int characterCount = Math.min(TITLE_CHARACTER_LIMIT, title.codePointCount(0, title.length()));
        return title.substring(0, title.offsetByCodePoints(0, characterCount));
    }

    private AiSessionVo toSessionVo(AiSession session) {
        AiSessionVo vo = new AiSessionVo();
        BeanUtils.copyProperties(session, vo);
        return vo;
    }

    private AiMessageVo toMessageVo(AiMessage message) {
        AiMessageVo vo = new AiMessageVo();
        BeanUtils.copyProperties(message, vo);
        return vo;
    }
}
