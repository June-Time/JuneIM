package com.june.im.common.util;

import com.june.im.common.exception.BizException;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

public class ImageUtil {

    private static final long TARGET_SIZE = 66 * 1024L;

    private static final double SCALE = 0.5D;

    private static final double QUALITY = 0.6D;

    private static final int MAX_COMPRESS_COUNT = 5;

    public static byte[] compress(MultipartFile file) {
        try {
            byte[] imageBytes = file.getBytes();
            int compressCount = 0;

            while (imageBytes.length > TARGET_SIZE && compressCount < MAX_COMPRESS_COUNT) {
                ByteArrayInputStream inputStream = new ByteArrayInputStream(imageBytes);
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

                Thumbnails.of(inputStream)
                        .scale(SCALE)
                        .outputQuality(QUALITY)
                        .toOutputStream(outputStream);

                imageBytes = outputStream.toByteArray();

                compressCount++;
            }

            return imageBytes;
        } catch (Exception e) {
            throw new BizException("压缩图片失败");
        }
    }
}
