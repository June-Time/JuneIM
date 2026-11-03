package com.june.im.ai.tool;

import com.june.im.ai.tool.model.AiFileInfo;
import com.june.im.ai.im.ImQueryClient;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 只读查询当前登录用户最近一小时上传的文件资料，不读取文件正文。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class FileTool {

    private final ImQueryClient imQueryClient;

    @Tool(description = "查询当前登录用户最近一小时通过 IM 文件接口上传的文件资料，按上传时间倒序最多返回10条，包含文件名、访问地址、字节大小和东八区上传时间。空列表不代表从未上传，达到10条时可能还有记录；不读取或解析文件正文。")
    public List<AiFileInfo> getRecentUploadedFiles() {
        return imQueryClient.recentFiles().stream().map(this::toFileInfo).toList();
    }

    @Tool(description = "按完整文件名精确查询当前登录用户最近一小时上传的文件资料，包含扩展名并区分大小写，按上传时间倒序最多返回10条。同名文件全部作为候选展示，不擅自选择版本；达到10条时可能还有记录，空列表不代表从未上传。不读取文件正文。")
    public List<AiFileInfo> getUploadedFilesByName(
            @ToolParam(description = "用户提供的完整原始文件名，包含扩展名，不能为空白；保留名称中的空格及大小写，不补全或改写。")
            String fileName) {
        if (!StringUtils.hasText(fileName)) {
            throw new BizException("文件名不能为空");
        }
        return imQueryClient.filesByName(fileName).stream().map(this::toFileInfo).toList();
    }

    private AiFileInfo toFileInfo(com.june.im.contract.AiFileInfo file) {
        return new AiFileInfo(file.fileName(), file.fileUrl(), file.fileSize(), file.uploadTime());
    }
}
