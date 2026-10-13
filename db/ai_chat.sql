-- JuneIM AI 对话建表脚本，用于已有 june_im 数据库。
-- 用法：mysql -uroot -p < db/ai_chat.sql
-- 仅创建 AI 表，不写入测试数据。

USE `june_im`;

CREATE TABLE IF NOT EXISTS `im_ai_session` (
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'AI会话主键ID',
    `user_id`     BIGINT      NOT NULL COMMENT '所属用户ID',
    `title`       VARCHAR(64) NOT NULL COMMENT '会话标题，首条用户消息前32个Unicode字符',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '会话创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近一轮成功回复时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_update_id` (`user_id`, `update_time`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='AI会话表';

CREATE TABLE IF NOT EXISTS `im_ai_message` (
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'AI消息主键ID',
    `session_id`  BIGINT      NOT NULL COMMENT '所属会话ID',
    `role`        VARCHAR(16) NOT NULL COMMENT '消息角色：user用户，assistant助手',
    `content`     MEDIUMTEXT  NOT NULL COMMENT '消息正文',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '消息时间',
    PRIMARY KEY (`id`),
    KEY `idx_session_id_id` (`session_id`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='AI会话消息表';
