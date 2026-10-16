package com.june.im.ai.tool;

import com.june.im.ai.knowledge.VectorStoreService;
import com.june.im.ai.knowledge.WordDocumentProcessor;
import com.june.im.ai.tool.file.FileUploadMemory;
import com.june.im.ai.tool.file.FileUploadMemory.UploadedFile;
import com.june.im.ai.tool.knowledge.AiKnowledgeChunk;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 当前用户个人知识库的显式导入、相似检索及清空，不自动处理上传文件。
 */
@RequiredArgsConstructor
@Slf4j
public class KnowledgeTool {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final FileUploadMemory fileUploadMemory;
    private final WordDocumentProcessor wordDocumentProcessor;
    private final VectorStoreService vectorStoreService;

    @Tool(description = "在当前登录用户的个人知识库中检索相关文本，返回真实文件名、从1开始的片段序号、正文及相似度。仅在需要知识库依据时调用；回答引用《文件名》片段N，不编造页码。空列表表示未检索到依据。")
    public List<AiKnowledgeChunk> queryKnowledge(
            @ToolParam(description = "要在个人知识库中查找的问题或内容，不能为空白。") String query) {
        Long userId = currentUserId();
        if (!StringUtils.hasText(query)) {
            throw new BizException("知识库查询内容不能为空");
        }
        List<AiKnowledgeChunk> chunks = vectorStoreService.query(userId, query);
        log.info("知识库查询成功，userId = {}, count = {}", userId, chunks.size());
        return chunks;
    }

    @Tool(description = "仅在用户明确要求导入或更新知识库时调用。使用当前用户最近一小时内最新一次同名上传的.docx，完整原始名称精确匹配，保留空格及大小写。不同文件追加，同名先删旧片段再写新版，失败不保证恢复旧版；不接受URL或路径。返回成功后才说明已入库。")
    public String updateKnowledge(
            @ToolParam(description = "完整原始Word文件名，含.docx扩展名，不能为空白；保留名称空格和大小写，不补全或改写，选取最新一次同名上传。")
            String fileName) throws Exception {
        Long userId = currentUserId();
        if (!StringUtils.hasText(fileName)) {
            throw new BizException("文件名不能为空");
        }
        List<UploadedFile> uploads = fileUploadMemory.get(userId);
        UploadedFile file = uploads == null ? null : uploads.stream()
                .filter(upload -> upload.fileName().equals(fileName))
                // 上传记录由 FileUploadMemory 按登记顺序倒序保存，同一时刻也优先最新上传。
                .findFirst().orElse(null);
        if (file == null) {
            throw new BizException("最近一小时内没有该文件的有效上传记录，请重新上传后再导入");
        }
        // 先完整解析，确保不因格式或空白文档而删除已有片段。
        List<Document> chunks = wordDocumentProcessor.process(file);
        vectorStoreService.replaceFile(userId, fileName, chunks);
        log.info("知识库更新成功，userId = {}, count = {}", userId, chunks.size());
        return "已使用最新同名上传更新个人知识库：文件《" + fileName + "》，上传时间"
                + TIME_FORMAT.format(file.uploadTime()) + "（东八区），共写入" + chunks.size() + "个片段。";
    }

    @Tool(description = "用户明确要求清空本人整个知识库时直接执行；删除当前用户全部知识片段，保留原始文件、其他用户内容及其他Redis数据。不删除既有聊天历史；目标含糊时先询问，不调用此工具。")
    public String clearKnowledge() {
        Long userId = currentUserId();
        int count = vectorStoreService.clear(userId);
        log.info("知识库清空成功，userId = {}, count = {}", userId, count);
        return "已清空你的个人知识库，原始文件、其他用户资料和已有聊天历史均保留。";
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ErrorConstant.USER_NOT_LOGIN);
        }
        return userId;
    }
}
