package com.june.im.ai.service;

import com.june.im.common.exception.BizException;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * 无状态的内部模型调用服务；会话上下文由后续业务模块提供。
 */
public interface AgentService {

    /**
     * 同步调用模型与已注册的只读时间、用户、群组和聊天工具，每次请求独立，不保存会话。
     * 工具选择、执行与结果回传由模型的内置工具执行流程完成。
     * 聊天摘要由本轮模型根据聊天工具返回的真实记录整理。
     *
     * @param prompt 本轮消息及可选的模型参数
     * @return 完整模型响应，包括生成结果和 Token 用量
     * @throws BizException 模型调用失败，或工具业务异常传播到服务时抛出
     */
    ChatResponse chat(Prompt prompt);
}
