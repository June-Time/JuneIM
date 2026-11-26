-- ============================================================================
-- JuneIM 已有数据库升级（MySQL 8.0+，截至 2026-11-26）
-- ============================================================================
-- 基线：用户提供的 june_im.sql（2026-11-26 导出，11 张表）。
-- 已有 AI 表及 im_file.user_id / uk_user_md5，无需重复迁移。
-- 缺少 Outbox、私聊 conv_key / seq_no、群聊 seq_no 及对应索引。
--
-- 用法（mysql 客户端内）：
--   SOURCE D:/Projects/JuneIM/db/migration/20261126_upgrade_current_schema.sql;
--
-- 执行顺序：备份数据库；暂停发送入口并等待旧聊天 MQ 积压消费完成；
-- 停止全部旧 IM 实例；执行本文件一次；验证结果；启动新版。
-- 若已有旧 Outbox，应先清空待发布任务和 MQ 积压，改用适配该库状态的迁移。
-- 本脚本替代该基线上的 20261105 Outbox + 20261109 序号迁移，不要重复执行三份脚本。
-- 新库使用 db/init.sql；本文件不写入演示数据，不删除现有记录，不补发历史消息。
-- DDL 隐式提交，整份脚本不是原子事务；失败后检查已完成步骤，不要盲目重跑或使用 --force。
-- 不修改 Redis 已读位置、序号计数器或去重标记；缺失的序号计数器由发送代码按数据库校正。
-- 历史群已读时间不迁移，新 Redis 已读位置缺失时按 0 处理。
--
-- 第一条 ALTER 即检查基线：已迁移的数据库会因重复字段报错，避免重新回填已有 seq_no。
-- ============================================================================

SET NAMES utf8mb4;
USE `june_im`;

-- 1. 私聊会话键及会话内序号。先允许 NULL，以便为既有数据回填。
ALTER TABLE `im_private_message`
    ADD COLUMN `conv_key` VARCHAR(64) NULL COMMENT '双方共享会话键：较小用户ID_较大用户ID' AFTER `receiver_id`,
    ADD COLUMN `seq_no` BIGINT NULL COMMENT '会话内递增序号，允许回滚空洞' AFTER `conv_key`;

UPDATE `im_private_message`
SET `conv_key` = CONCAT(LEAST(`sender_id`, `receiver_id`), '_', GREATEST(`sender_id`, `receiver_id`));

-- 按双方共享会话分区、消息 ID 升序编号，不使用可能重复的发送时间。
WITH `ranked` AS (
    SELECT `id`, ROW_NUMBER() OVER (PARTITION BY `conv_key` ORDER BY `id`) AS `seq`
    FROM `im_private_message`
)
UPDATE `im_private_message` AS `m`
    JOIN `ranked` AS `r` ON `m`.`id` = `r`.`id`
SET `m`.`seq_no` = `r`.`seq`;

-- status 保持原值；导出数据及代码均使用 0未读、1已读，旧的四状态注释不作为转换依据。
-- /read 按 id 边界更新，因此使用 idx_private_read_id，而非早期迁移中的 read_seq 索引。
ALTER TABLE `im_private_message`
    MODIFY COLUMN `conv_key` VARCHAR(64) NOT NULL COMMENT '双方共享会话键：较小用户ID_较大用户ID',
    MODIFY COLUMN `seq_no` BIGINT NOT NULL COMMENT '会话内递增序号，允许回滚空洞',
    MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 0 COMMENT '接收方阅读状态：0未读、1已读',
    ADD UNIQUE KEY `uk_private_conv_seq` (`conv_key`, `seq_no`),
    ADD KEY `idx_private_conv_time` (`conv_key`, `send_time`),
    ADD KEY `idx_private_read_id` (`sender_id`, `receiver_id`, `status`, `id`);

-- 2. 群聊序号。群消息共享 status 不再表示每位成员的个人已读状态，保留原数据值。
ALTER TABLE `im_group_message`
    ADD COLUMN `seq_no` BIGINT NULL COMMENT '群内递增序号，允许回滚空洞' AFTER `group_id`;

WITH `ranked` AS (
    SELECT `id`, ROW_NUMBER() OVER (PARTITION BY `group_id` ORDER BY `id`) AS `seq`
    FROM `im_group_message`
)
UPDATE `im_group_message` AS `m`
    JOIN `ranked` AS `r` ON `m`.`id` = `r`.`id`
SET `m`.`seq_no` = `r`.`seq`;

ALTER TABLE `im_group_message`
    MODIFY COLUMN `seq_no` BIGINT NOT NULL COMMENT '群内递增序号，允许回滚空洞',
    MODIFY COLUMN `content_type` TINYINT NOT NULL DEFAULT 1 COMMENT '消息内容类型：1文本，2图片，3文件',
    MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 0 COMMENT '初始未读状态；成员个人已读位置存Redis',
    ADD UNIQUE KEY `uk_group_seq` (`group_id`, `seq_no`);

-- 3. 新增 Outbox，与聊天记录在同一事务内保存；仅发布迁移后新建的任务。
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

-- 4. 迁移结果。表数应为 12，invalid_* 和历史 outbox_records 均应为 0。
SELECT COUNT(*) AS `table_count`
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE';

SELECT COUNT(*) AS `invalid_private_records`
FROM `im_private_message`
WHERE `conv_key` <> CONCAT(LEAST(`sender_id`, `receiver_id`), '_', GREATEST(`sender_id`, `receiver_id`))
   OR `seq_no` <= 0;

SELECT COUNT(*) AS `invalid_group_records`
FROM `im_group_message`
WHERE `seq_no` <= 0;

SELECT COUNT(*) AS `outbox_records` FROM `im_message_outbox`;

SELECT TABLE_NAME, INDEX_NAME, NON_UNIQUE,
       GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS `indexed_columns`
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('im_private_message', 'im_group_message', 'im_message_outbox')
GROUP BY TABLE_NAME, INDEX_NAME, NON_UNIQUE
ORDER BY TABLE_NAME, INDEX_NAME;
