package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 数据库到 RabbitMQ 的发布记录，与聊天消息在同一事务内保存。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_message_outbox")
public class MessageOutbox {
    /** 本地发布记录的自增主键；作为 AMQP messageId，同一记录重试时保持不变。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 聊天消息类型：2 为私聊，3 为群聊；与 messageId 组成唯一索引。 */
    private Integer messageType;

    /** 对应私聊或群聊记录的主键，用于关联业务消息，区别于本地发布记录的 id。 */
    private Long messageId;

    /** 发布目标交换机，创建记录时保存，重试时沿用。 */
    private String exchangeName;

    /** 发布路由键，与 exchangeName 一起确定消息的路由目标。 */
    private String routingKey;

    /** 完整 ReceiveMessage 的 JSON 快照，包含接收者和聊天内容；重试时直接作为消息正文发送。 */
    private String payload;

    /** 发布状态：0=PENDING 待发布，1=SENDING 发布中，2=SENT 已收到 Broker ACK 且未被退回。 */
    private Integer status;

    /** 成功抢占的发布尝试次数；每次抢占递增，用于计算失败后的退避时间。 */
    private Integer attemptCount;

    /** 下次允许尝试发布的时间；仅到期的 PENDING 记录可以被抢占。 */
    private LocalDateTime nextRetryTime;

    /** 本次抢占生成的唯一令牌；成功和失败回写均须匹配，防止旧任务覆盖接管任务的状态。 */
    private String lockToken;

    /** 本次发布租约的截止时间；SENDING 记录到期后可由扫描任务回收并重新投递。 */
    private LocalDateTime lockUntil;

    /** 最近一次发布失败或租约过期的原因，最多 1000 字符，不保存聊天正文；成功后清空。 */
    private String lastError;

    /** 本地发布记录的创建时间，由 Java 端在创建记录时赋值。 */
    private LocalDateTime createTime;

    /** 本地发布记录最近一次状态更新的时间，由 Java 端在抢占、重试、租约回收和发布成功时赋值。 */
    private LocalDateTime updateTime;

    /** 收到 Broker ACK 且未被退回后，成功回写 SENT 的时间，不代表消费者或客户端已收到。 */
    private LocalDateTime sentTime;
}
