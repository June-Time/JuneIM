-- MySQL 8：消息序号迁移，不新增业务表。
-- 先暂停发送入口，让旧服务清空 Outbox 待发布记录和聊天 MQ 积压，再停止所有旧实例。
-- 连接到目标数据库后手动执行一次；DDL 会隐式提交，执行前备份。
-- 新库直接使用 db/init.sql。此脚本不发送历史消息，也不改变私聊已读状态。
-- 群聊改读 im:read:group:position:{groupId}，旧时间 Hash 不迁移，新位置从0开始。

ALTER TABLE `im_private_message`
    ADD COLUMN `conv_key` VARCHAR(64) NULL COMMENT '双方共享会话键：较小用户ID_较大用户ID' AFTER `receiver_id`,
    ADD COLUMN `seq_no` BIGINT NULL COMMENT '会话内递增序号，允许回滚空洞' AFTER `conv_key`;

UPDATE `im_private_message`
SET `conv_key` = CONCAT(LEAST(`sender_id`, `receiver_id`), '_', GREATEST(`sender_id`, `receiver_id`));

-- 窗口函数的结果由 MySQL 物化，按既有ID回填，不依赖可能相同的发送时间。
WITH `ranked` AS (
    SELECT `id`, ROW_NUMBER() OVER (PARTITION BY `conv_key` ORDER BY `id`) AS `seq`
    FROM `im_private_message`
)
UPDATE `im_private_message` AS `m`
    JOIN `ranked` AS `r` ON `m`.`id` = `r`.`id`
SET `m`.`seq_no` = `r`.`seq`;

ALTER TABLE `im_private_message`
    MODIFY COLUMN `conv_key` VARCHAR(64) NOT NULL COMMENT '双方共享会话键：较小用户ID_较大用户ID',
    MODIFY COLUMN `seq_no` BIGINT NOT NULL COMMENT '会话内递增序号，允许回滚空洞',
    ADD UNIQUE KEY `uk_private_conv_seq` (`conv_key`, `seq_no`),
    ADD KEY `idx_private_conv_time` (`conv_key`, `send_time`),
    ADD KEY `idx_private_read_seq` (`sender_id`, `receiver_id`, `status`, `seq_no`);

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
    MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 0 COMMENT '初始未读状态；成员个人已读位置存Redis',
    ADD UNIQUE KEY `uk_group_seq` (`group_id`, `seq_no`);
