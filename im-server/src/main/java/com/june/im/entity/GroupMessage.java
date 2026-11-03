package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.june.im.model.message.MessageStatusType;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("im_group_message")
public class GroupMessage {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long senderId;

    private Long groupId;

    private Integer contentType;

    private String content;

    // 不同的用户的状态通过redis存储
    // 默认为已读
    private Integer status = MessageStatusType.READ.code();

    private LocalDateTime sendTime;
}
