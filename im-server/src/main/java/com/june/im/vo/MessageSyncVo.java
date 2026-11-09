package com.june.im.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class MessageSyncVo<T> {

    private List<T> messages;

    /** 客户端保存本页消息后再保存此游标；末页推进到 upperSeq。 */
    private Long nextSeq;

    /** 本轮同步固定的已提交上界，后续页原样携带。 */
    private Long upperSeq;

    private boolean hasMore;

    /** 本次查询允许返回消息的最早时间。 */
    private LocalDateTime retentionStartTime;

    /** 请求序号区间内确实存在超出保留范围的消息。 */
    private boolean historyTruncated;
}
