package com.june.im.ai.service;

import com.june.im.common.exception.BizException;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * 无状态的内部模型调用服务；会话上下文由后续业务模块提供。
 */
public interface AgentService {

    /**
     * 同步调用模型，每次调用独立，不保存会话也不执行业务工具。
     *
     * @param prompt 本轮消息及可选的模型参数
     * @return 完整模型响应，包括生成结果和 Token 用量
     * @throws BizException 模型调用过程中发生运行时异常时抛出
     */
    ChatResponse chat(Prompt prompt);
}
