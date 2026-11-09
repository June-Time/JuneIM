package com.june.im.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GroupMessageStateVo {

    private Long latestMessageId;

    private Long latestSeq;

    /** 当前用户已读的消息位置，空会话或尚未阅读时为0。 */
    private Long myReadMessageId;

    /** 最近30天内，其他人发给当前用户的未读消息数。 */
    private Long unreadCount;
}
