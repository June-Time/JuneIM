package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.FileConstant;
import com.june.im.common.exception.BizException;
import com.june.im.common.util.ImageUtil;
import com.june.im.common.util.MinioUtil;
import com.june.im.entity.Image;
import com.june.im.mapper.ImageMapper;
import com.june.im.service.ImageService;
import com.june.im.vo.ImageVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ImageServiceImpl extends ServiceImpl<ImageMapper, Image> implements ImageService {

    private final MinioUtil minioUtil;

    @Override
    public ImageVo upload(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        long fileSize = file.getSize();

        if (originalFilename == null || originalFilename.length() > FileConstant.MAX_IMAGE_NAME_LENGTH) {
            throw new BizException("图片名长度不能超过66个字符");
        }

        if (fileSize > FileConstant.MAX_IMAGE_SIZE) {
            throw new BizException("图片大小不能超过10M");
        }

        try {
            BufferedImage bufferedImage = ImageIO.read(file.getInputStream());
            if (bufferedImage == null) {
                throw new BizException("文件不是有效图片");
            }

            ImageVo imageVo = new ImageVo();
            imageVo.setHeight(bufferedImage.getHeight());
            imageVo.setWidth(bufferedImage.getWidth());

            String md5 = DigestUtils.md5DigestAsHex(file.getInputStream());
            Image existImage = lambdaQuery().eq(Image::getMd5, md5).one();
            if (existImage != null) {
                imageVo.setImagePath(existImage.getImagePath());
                imageVo.setCompressedImagePath(existImage.getCompressedImagePath());
                return imageVo;
            }

            String imagePath = minioUtil.upload(file, FileConstant.IMAGE_PATH);

            if (imagePath == null) {
                throw new BizException("上传图片失败");
            }

            imagePath = minioUtil.generateUrl(imagePath);
            imageVo.setImagePath(imagePath);

            if (fileSize > FileConstant.MAX_COMPRESSED_IMAGE_SIZE) {
                byte[] compressedBytes = ImageUtil.compress(file);

                String compressedImagePath = minioUtil.upload(
                        compressedBytes,
                        FileConstant.IMAGE_PATH,
                        originalFilename,
                        file.getContentType()
                );

                if (compressedImagePath == null) {
                    throw new BizException("上传压缩图片失败");
                }

                compressedImagePath = minioUtil.generateUrl(compressedImagePath);
                imageVo.setCompressedImagePath(compressedImagePath);
            } else {
                imageVo.setCompressedImagePath(imagePath);
            }

            Image image = Image.builder()
                    .imageName(originalFilename)
                    .imagePath(imagePath)
                    .compressedImagePath(imageVo.getCompressedImagePath())
                    .imageSize(fileSize)
                    .md5(md5)
                    .uploadTime(LocalDateTime.now())
                    .build();

            save(image);

            return imageVo;
        } catch (Exception e) {
            throw new BizException("上传图片失败");
        }
    }
}
