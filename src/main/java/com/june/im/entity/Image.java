package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_image")
public class Image {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String imageName;

    private String imagePath;

    private String compressedImagePath;

    private Long imageSize;

    private String md5;

    private LocalDateTime uploadTime;
}
