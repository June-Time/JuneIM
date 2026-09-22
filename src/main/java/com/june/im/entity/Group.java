package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_group")
public class Group {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String groupName;

    private String avatar;

    private String description;

    private Long ownerId;

    private int memberCount;

    private LocalDateTime createTime;
}
