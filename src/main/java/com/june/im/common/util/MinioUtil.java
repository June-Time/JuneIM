package com.june.im.common.util;

import cn.hutool.core.util.IdUtil;
import com.june.im.common.exception.BizException;
import com.june.im.config.properties.MinioProperties;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

@Slf4j
@Component
@RequiredArgsConstructor
public class MinioUtil {

    private final MinioClient minioClient;

    private final MinioProperties minioProperties;

    /**
     * 判断bucket是否存在
     * @return
     */
    public boolean existBucket(){
        String bucketName = minioProperties.getBucketName();

        try {
            return minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build());
        } catch (Exception e) {
            log.error("查询MinIO失败", e);
        }

        return false;
    }

    /**
     * 创建bucket
     */
    public void makeBucket(){
        String bucketName = minioProperties.getBucketName();

        try {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
        } catch (Exception e) {
            log.error("创建MinIO失败", e);
        }
    }

    /**
     * 设置bucket的公开权限
     */
    public void setBucketPublic(){
        String bucketName = minioProperties.getBucketName();
        String policy = """
            {
              "Version": "2012-10-17",
              "Statement": [
                {
                  "Effect": "Allow",
                  "Principal": {
                    "AWS": ["*"]
                  },
                  "Action": [
                    "s3:GetBucketLocation",
                    "s3:ListBucket"
                  ],
                  "Resource": [
                    "arn:aws:s3:::%s"
                  ]
                },
                {
                  "Effect": "Allow",
                  "Principal": {
                    "AWS": ["*"]
                  },
                  "Action": [
                    "s3:GetObject"
                  ],
                  "Resource": [
                    "arn:aws:s3:::%s/*"
                  ]
                }
              ]
            }
            """.formatted(bucketName, bucketName);

        try {
            minioClient.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucketName).config(policy).build());
        } catch (Exception e) {
            log.error("设置MinIO公开权限失败", e);
        }
    }

    /**
     * 生成文件访问路径
     * @param filePath
     * @return
     */
    public String generateUrl(String filePath){
        return minioProperties.getDomain() + "/" + minioProperties.getBucketName() + "/" + filePath;
    }

    /**
     *
     * @param file 文件
     * @param typePath 文件类型，用于生成minio中的文件路径
     * @return
     */
    public String upload(MultipartFile file, String typePath){
        String originalFilename = file.getOriginalFilename();

        if (originalFilename == null){
            throw new BizException("文件名不能为空");
        }

        //最终生成的路径 域名/bucketName/文件类型/时间戳/雪花算法.xxx
        String filePath = typePath
                + "/" + TimeUtil.getCurrentDateStamp()
                + "/" + IdUtil.getSnowflakeNextIdStr()
                + "." + FileUtil.getFileExtension(originalFilename);
        try {
            // 存储文件到minio
            InputStream inputStream = file.getInputStream();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(minioProperties.getBucketName())
                    .object(filePath)
                    .stream(inputStream, file.getSize(), -1)
                    .contentType(file.getContentType())
                    .build());
        } catch (Exception e) {
            log.error("上传文件失败", e);

            throw new BizException("上传文件失败");
        }

        return filePath;
    }

    public String upload(byte[] fileBytes, String typePath, String originalFilename, String contentType){

        //最终生成的路径 域名/bucketName/文件类型/时间戳/雪花算法.xxx
        String filePath = typePath
                + "/" + TimeUtil.getCurrentDateStamp()
                + "/" + IdUtil.getSnowflakeNextIdStr()
                + "." + FileUtil.getFileExtension(originalFilename);
        try {
            // 生成用于上传图片的输入流
            InputStream inputStream = new ByteArrayInputStream(fileBytes);
            // 存储图片到minio
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(minioProperties.getBucketName())
                    .object(filePath)
                    .stream(inputStream, fileBytes.length, -1)
                    .contentType(contentType)
                    .build());

        } catch (Exception e) {
            log.error("上传文件失败", e);

            throw new BizException("上传文件失败");
        }

        return filePath;
    }

}
