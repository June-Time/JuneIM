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
import java.io.IOException;
import java.io.InputStream;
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

        try (InputStream imageStream = file.getInputStream();
             InputStream digestStream = file.getInputStream()) {
            BufferedImage bufferedImage = ImageIO.read(imageStream);
            if (bufferedImage == null) {
                throw new BizException("文件不是有效图片");
            }

            ImageVo.ImageVoBuilder imageVo = ImageVo.builder()
                    .height(bufferedImage.getHeight())
                    .width(bufferedImage.getWidth());

            String md5 = DigestUtils.md5DigestAsHex(digestStream);
            Image existImage = lambdaQuery().eq(Image::getMd5, md5).one();
            if (existImage != null) {
                return imageVo.imagePath(existImage.getImagePath())
                        .compressedImagePath(existImage.getCompressedImagePath())
                        .build();
            }

            String imagePath = minioUtil.generateUrl(minioUtil.upload(file, FileConstant.IMAGE_PATH));
            String compressedImagePath = imagePath;

            if (fileSize > FileConstant.MAX_COMPRESSED_IMAGE_SIZE) {
                byte[] compressedBytes = ImageUtil.compress(file);

                compressedImagePath = minioUtil.generateUrl(minioUtil.upload(
                        compressedBytes,
                        FileConstant.IMAGE_PATH,
                        originalFilename,
                        file.getContentType()
                ));
            }

            Image image = Image.builder()
                    .imageName(originalFilename)
                    .imagePath(imagePath)
                    .compressedImagePath(compressedImagePath)
                    .imageSize(fileSize)
                    .md5(md5)
                    .uploadTime(LocalDateTime.now())
                    .build();

            save(image);

            return imageVo.imagePath(imagePath)
                    .compressedImagePath(compressedImagePath)
                    .build();
        } catch (IOException e) {
            throw new BizException("上传图片失败");
        }
    }
}
