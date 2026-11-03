package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.FileConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.MinioUtil;
import com.june.im.entity.File;
import com.june.im.mapper.FileMapper;
import com.june.im.service.FileService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class FileServiceImpl extends ServiceImpl<FileMapper, File> implements FileService {

    private final MinioUtil minioUtil;

    @PostConstruct
    private void init() {
        // 判断bucket是否存在，如果不存在则创建并设置公开权限
        if (!minioUtil.existBucket()){
            minioUtil.makeBucket();
            minioUtil.setBucketPublic();
        }
    }

    @Override
    public String upload(MultipartFile file) {
        Long userId = UserContext.getUserId();
        String fileName = file.getOriginalFilename();

        if (fileName.length() > FileConstant.MAX_FILE_NAME_LENGTH){
            throw new BizException("文件名长度不能超过66个字");
        }

        if (file.getSize() > FileConstant.MAX_FILE_SIZE){
            throw new BizException("文件大小不能大于10M");
        }

        String md5;
        try (InputStream inputStream = file.getInputStream()) {
            md5 = DigestUtils.md5DigestAsHex(inputStream);
        } catch (IOException e) {
            throw new BizException("上传文件失败");
        }

        // 同一用户重复上传同一内容时刷新本人的最近上传记录，避免命中 (user_id, md5) 唯一键。
        File userFile = lambdaQuery().eq(File::getUserId, userId).eq(File::getMd5, md5).one();
        if (userFile != null) {
            userFile.setFileName(fileName);
            userFile.setFileSize(file.getSize());
            userFile.setUploadTime(LocalDateTime.now());
            if (!updateById(userFile)) {
                throw new IllegalStateException("文件记录更新失败");
            }
            return userFile.getFilePath();
        }

        // 秒传时复用已有对象，但登记当前用户、原始文件名与上传时间。
        File existFile = lambdaQuery().eq(File::getMd5, md5).one();
        if (existFile != null) {
            save(File.builder()
                    .userId(userId)
                    .fileName(fileName)
                    .filePath(existFile.getFilePath())
                    .fileSize(file.getSize())
                    .md5(md5)
                    .uploadTime(LocalDateTime.now())
                    .build());
            return existFile.getFilePath();
        }

        String filePath = minioUtil.upload(file, FileConstant.FILE_PATH);
        if (filePath == null) {
            throw new BizException("上传文件失败");
        }
        filePath = minioUtil.generateUrl(filePath);

        File saveFile = File.builder()
                .userId(userId)
                .fileName(fileName)
                .filePath(filePath)
                .fileSize(file.getSize())
                .md5(md5)
                .uploadTime(LocalDateTime.now())
                .build();
        if (!save(saveFile)) {
            throw new IllegalStateException("文件记录保存失败");
        }
        return filePath;
    }

}
