package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.service.ImageService;
import com.june.im.vo.ImageVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/image")
@Tag(name = "图片相关接口")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    @PostMapping
    @Operation(summary = "上传图片")
    public Result<ImageVo> upload(@RequestParam("file") MultipartFile file){
        ImageVo imageVo = imageService.upload(file);

        return Result.ok(imageVo);
    }
}
