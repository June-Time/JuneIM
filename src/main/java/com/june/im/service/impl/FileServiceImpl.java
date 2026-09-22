package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.FileConstant;
import com.june.im.common.exception.BizException;
import com.june.im.common.util.MinioUtil;
import com.june.im.config.properties.MinioProperties;
import com.june.im.entity.File;
import com.june.im.mapper.FileMapper;
import com.june.im.service.FileService;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.SetBucketPolicyArgs;
import io.minio.errors.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;

@Service
@Slf4j
public class FileServiceImpl extends ServiceImpl<FileMapper, File> implements FileService {

    @Resource
    private MinioUtil minioUtil;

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

        if (file.getOriginalFilename().length() > FileConstant.MAX_FILE_NAME_LENGTH){
            throw new BizException("文件名长度不能超过66个字");
        }

        if (file.getSize() > FileConstant.MAX_FILE_SIZE){
            throw new BizException("文件大小不能大于10M");
        }

        try {
            // 通过md5判断文件是否已存在, 如果存在则返回文件路径
            String md5 = DigestUtils.md5DigestAsHex(file.getInputStream());
            File existFile = lambdaQuery().eq(File::getMd5, md5).one();

            if (existFile != null){
                return existFile.getFilePath();
            }

            // 上传文件到minio
            String filePath = minioUtil.upload(file, FileConstant.FILE_PATH);

            if (filePath == null){
                throw new BizException("上传文件失败");
            }

            filePath = minioUtil.generateUrl(filePath);

            File saveFile = File.builder()
                    .fileName(file.getOriginalFilename())
                    .filePath(filePath)
                    .fileSize(file.getSize())
                    .md5(md5)
                    .uploadTime(LocalDateTime.now())
                    .build();

            save(saveFile);

            return filePath;
        } catch (IOException e) {
            throw new BizException("上传文件失败");
        }
    }

}
