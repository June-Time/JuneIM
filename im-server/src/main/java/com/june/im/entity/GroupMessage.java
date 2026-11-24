package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_group_message")
public class GroupMessage {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long senderId;

    private Long groupId;

    /** 群内递增序号，与本群消息 ID 同序，允许存在回滚空洞。 */
    private Long seqNo;

    private Integer contentType;

    private String content;

    /** 发送时的状态快照；成员个人已读位置通过会话状态接口获取。 */
    private Integer status;

    private LocalDateTime sendTime;
}
