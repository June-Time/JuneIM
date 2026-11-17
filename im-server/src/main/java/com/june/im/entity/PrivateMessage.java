package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_private_message")
public class PrivateMessage {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long senderId;

    private Long receiverId;

    /** 双方共享的会话键：较小用户 ID_较大用户 ID。 */
    private String convKey;

    /** 会话内递增序号；回滚允许留下空洞，不代表全局顺序。 */
    private Long seqNo;

    private Integer contentType;

    private String content;

    /** 数据库仅保留初始值；同步响应按接收方的 Redis 已读游标计算：0 未读，1 已读。 */
    private Integer status;

    private LocalDateTime sendTime;
}
