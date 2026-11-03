package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.entity.Image;
import com.june.im.vo.ImageVo;
import org.springframework.web.multipart.MultipartFile;

public interface ImageService extends IService<Image> {
    ImageVo upload(MultipartFile file);
}
