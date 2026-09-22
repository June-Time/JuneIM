package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.entity.File;
import org.springframework.web.multipart.MultipartFile;

public interface FileService extends IService<File> {
    String upload(MultipartFile file);
}
