package com.june.im.ai.knowledge;

import com.june.im.ai.tool.file.FileUploadMemory.UploadedFile;
import com.june.im.common.exception.BizException;
import com.june.im.config.properties.MinioProperties;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * 仅从已登记上传记录读取配置桶内的 DOCX，不下载任意 HTTP URL。
 */
@RequiredArgsConstructor
public class WordDocumentProcessor {

    private final MinioClient minioClient;
    private final MinioProperties minioProperties;
    private final TokenTextSplitter textSplitter;

    public List<Document> process(UploadedFile file) throws Exception {
        if (!file.fileName().toLowerCase().endsWith(".docx")) {
            throw new BizException("知识库目前仅支持 .docx 文件");
        }
        String prefix = minioProperties.getDomain() + "/" + minioProperties.getBucketName() + "/";
        if (!file.fileUrl().startsWith(prefix) || file.fileUrl().length() == prefix.length()) {
            throw new BizException("上传记录不属于当前文件存储，请重新上传");
        }
        String objectName = file.fileUrl().substring(prefix.length());
        StringBuilder text = new StringBuilder();
        try (InputStream input = minioClient.getObject(GetObjectArgs.builder()
                .bucket(minioProperties.getBucketName()).object(objectName).build());
             XWPFDocument document = new XWPFDocument(input)) {
            appendBody(document.getBodyElements(), text);
        }
        if (!StringUtils.hasText(text)) {
            throw new BizException("Word 文件没有可入库的正文文本");
        }
        List<Document> chunks = textSplitter.apply(List.of(new Document(text.toString())));
        if (chunks.isEmpty()) {
            throw new BizException("Word 文件没有可入库的正文文本");
        }
        return chunks;
    }

    private void appendBody(List<IBodyElement> elements, StringBuilder text) {
        for (IBodyElement element : elements) {
            if (element instanceof XWPFParagraph paragraph) {
                if (StringUtils.hasText(paragraph.getText())) {
                    text.append(paragraph.getText()).append('\n');
                }
            } else if (element instanceof XWPFTable table) {
                for (XWPFTableRow row : table.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        // 单元格也按正文元素顺序读取，包含嵌套表格。
                        appendBody(cell.getBodyElements(), text);
                        text.append('\t');
                    }
                    text.append('\n');
                }
            }
        }
    }
}
