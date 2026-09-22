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
@TableName("im_friend_application")
public class FriendApplication {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long applicantId;

    private Long receiverId;

    private String applyMessage;

    private Integer status;

    private Integer isRead;

    private LocalDateTime createTime;
}
