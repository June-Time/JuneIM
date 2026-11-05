-- 在现有 june_im 数据库中执行；只建表，不补发历史消息，不自动执行。
-- 新库也可使用 db/init.sql。SENT 表示 Broker ACK 且未退回，不表示客户端收到。
CREATE TABLE IF NOT EXISTS `im_message_outbox` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '本地消息ID，作为AMQP messageId',
    `message_type`    TINYINT      NOT NULL COMMENT '消息类型：2私聊，3群聊',
    `message_id`      BIGINT       NOT NULL COMMENT '对应聊天消息表主键',
    `exchange_name`   VARCHAR(255) NOT NULL COMMENT '目标交换机',
    `routing_key`     VARCHAR(255) NOT NULL COMMENT '目标路由键',
    `payload`         LONGTEXT     NOT NULL COMMENT '完整ReceiveMessage JSON及接收者快照',
    `status`          TINYINT      NOT NULL DEFAULT 0 COMMENT '0待发布，1发布中，2已发布',
    `attempt_count`   INT          NOT NULL DEFAULT 0 COMMENT '已抢占发布次数，失败持续重试',
    `next_retry_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '下次允许发布时间',
    `lock_token`      VARCHAR(36)  NULL COMMENT '每次抢占的唯一令牌',
    `lock_until`      DATETIME(3)  NULL COMMENT '发布租约到期时间',
    `last_error`      VARCHAR(1000) NULL COMMENT '最近失败原因，不保存聊天正文',
    `create_time`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `update_time`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `sent_time`       DATETIME(3)  NULL COMMENT 'Broker确认发布成功时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_message_type_id` (`message_type`, `message_id`),
    KEY `idx_status_retry_id` (`status`, `next_retry_time`, `id`),
    KEY `idx_status_lock_id` (`status`, `lock_until`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '聊天消息本地发布表，至少一次投递';
