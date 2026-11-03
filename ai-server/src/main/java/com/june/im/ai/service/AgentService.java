package com.june.im.ai.service;

import com.june.im.common.exception.BizException;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * 内部模型调用服务；共享 MessageChatMemoryAdvisor 按会话标识注入进程内历史与摘要。
 */
public interface AgentService {

    /**
     * 同步调用模型与已注册工具；记忆在进程内积累，成功对话由业务事务保存。
     * 工具选择、执行与结果回传由模型的内置工具执行流程完成。
     * 聊天摘要由本轮模型根据聊天工具返回的真实记录整理。
     * 文件工具仅查询当前用户最近一小时的上传资料和访问地址，不读取正文。
     * 可选知识库工具显式导入 DOCX、检索及清空；模型根据真实片段回答，不自动检索。
     *
     * @param prompt 本轮消息及可选的模型参数
     * @param conversationId 服务端生成的用户、会话标识；新会话使用独立临时标识
     * @return 完整模型响应，包括生成结果和 Token 用量
     * @throws BizException 工具调用中的参数、权限等业务错误
     * @throws RuntimeException 模型、工具或基础设施异常，保留原始异常由调用边界处理
     */
    ChatResponse chat(Prompt prompt, String conversationId);
}
