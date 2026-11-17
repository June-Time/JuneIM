package com.june.im.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PrivateMessageStateVo {

    private Long latestMessageId;

    private Long latestSeq;

    /** 本人的会话已读游标，可指向任意一方发送的消息；尚未上报时为 0。 */
    private Long myReadMessageId;

    /** 本人已读游标对应的会话序号，尚未上报时为 0。 */
    private Long myReadSeq;

    /** 对方的会话已读游标，可指向任意一方发送的消息；尚未上报时为 0。 */
    private Long peerReadMessageId;

    /** 对方已读游标对应的会话序号，尚未上报时为 0。 */
    private Long peerReadSeq;

    /** 最近30天内，其他人发给当前用户的未读消息数。 */
    private Long unreadCount;
}
