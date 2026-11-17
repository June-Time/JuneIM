-- ============================================================================
-- JuneIM 数据库初始化总脚本（可直接执行）
-- ============================================================================
-- 用法：
--   mysql -uroot -p < db/init.sql
--
-- 说明：
--   1. 本脚本会创建数据库 june_im 与全部 12 张业务表，并写入现有 IM 测试数据。
--   2. 建表使用 IF NOT EXISTS；已有旧结构需先手动执行 migration，不能靠本脚本升级。
--   3. 测试数据使用固定主键 + 先 DELETE 再 INSERT，可反复执行。
--   4. 表之间没有外键约束（互联网场景常见取舍），因此 scripts 的执行顺序
--      不影响建表，只影响测试数据的可读性。
--
-- 文件结构（本脚本 = schema/ + testdata/ 的合并）：
--   db/schema/01_user.sql                       im_user
--   db/schema/02_friend.sql                     im_friend、im_friend_application
--   db/schema/03_group.sql                      im_private_message、im_group、
--                                               im_group_member、im_group_message
--   db/schema/04_file.sql                       im_file、im_image
--   db/ai_chat.sql                             im_ai_session、im_ai_message
--   db/schema/99_create_database.sql            仅建库
--   db/testdata/01_test_users.sql               基础测试用户
--   db/testdata/02_message_test_data.sql        好友/群/群成员/历史消息
--
-- 测试账号（密码为 BCrypt 加密，已实测验证）：
--   im_msg_alice / 123456      群 1001 群主，Bob 的好友
--   im_msg_bob   / 123456      群成员，Alice 的好友
--   im_msg_carol / 123456      群成员，不是 Alice 的好友（用于非好友私聊失败场景）
--   test_user_01 / 123456      test_user_02 / 12345678
--   test_user_03 / abc123456   admin / admin123
--
-- ⚠️ 以上均为本地联调用的弱口令，部署到公网前必须删除或改密。
-- ============================================================================


-- ############################################################################
-- 第 0 部分：创建数据库
-- ############################################################################

CREATE DATABASE IF NOT EXISTS `june_im`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;

USE `june_im`;


-- ############################################################################
-- 第 1 部分：表结构（DDL）
-- ############################################################################

-- ---------------------------------------------------------------- 1.1 用户表
CREATE TABLE IF NOT EXISTS `im_user` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户主键ID',
    `username`    VARCHAR(32)  NOT NULL                COMMENT '用户名，当前版本登录账号',
    `password`    VARCHAR(255) NOT NULL                COMMENT '加密后的密码（BCrypt 密文固定 60 字符）',
    `nickname`    VARCHAR(32)  NOT NULL DEFAULT ''     COMMENT '用户昵称',
    `avatar`      VARCHAR(255) DEFAULT NULL            COMMENT '头像地址',
    -- 注意：与 entity/User.java、dto/UserDto.java 的校验保持一致（0男，1女）。
    -- 原 db 脚本注释写的是「0未知，1男，2女」，与代码冲突（仅注释层面）。
    `gender`      TINYINT      NOT NULL DEFAULT 0      COMMENT '性别：0男，1女（与 UserDto 的 @Min(0) @Max(1) 一致）',
    `signature`   VARCHAR(255) DEFAULT NULL            COMMENT '个性签名',
    `status`      TINYINT      NOT NULL DEFAULT 1      COMMENT '账号状态：1正常，2禁用（当前登录流程未校验该字段）',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='用户基础信息表';


-- ------------------------------------------------------------ 1.2 好友关系表
-- 好友关系按「有向」存储：A 与 B 是好友会插入 (A,B) 和 (B,A) 两行。
-- 好处是查「我的好友」为单方向索引扫描；代价是删除好友必须两次 DELETE，
-- 因此 FriendServiceImpl.delete() 必须加 @Transactional（当前缺失，属已知缺陷）。
CREATE TABLE IF NOT EXISTS `im_friend` (
    `id`          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '好友关系主键ID',
    `user_id`     BIGINT   NOT NULL                COMMENT '当前用户ID',
    `friend_id`   BIGINT   NOT NULL                COMMENT '好友用户ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '好友关系创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_friend` (`user_id`, `friend_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_friend_id` (`friend_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='好友关系表（双向两行）';


-- ------------------------------------------------------------ 1.3 好友申请表
-- 已知缺陷提示：本表没有唯一约束，同一对用户可重复提交申请；
-- 且 FriendApplicationServiceImpl.handle() 的 UPDATE 未带 status 条件，
-- 会一次性改写该对用户含「已拒绝」在内的全部历史申请。
-- 建议后续补：UNIQUE KEY uk_applicant_receiver (applicant_id, receiver_id)
CREATE TABLE IF NOT EXISTS `im_friend_application` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '好友申请主键ID',
    `applicant_id`  BIGINT       NOT NULL                COMMENT '申请人用户ID',
    `receiver_id`   BIGINT       NOT NULL                COMMENT '接收人用户ID',
    `apply_message` VARCHAR(255) DEFAULT NULL            COMMENT '好友申请备注',
    `status`        TINYINT      NOT NULL DEFAULT 0      COMMENT '申请状态：0待处理，1已同意，2已拒绝，3已取消',
    `is_read`       TINYINT      NOT NULL DEFAULT 0      COMMENT '接收方是否已读：0未读，1已读',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_receiver_status_time` (`receiver_id`, `status`, `create_time`),
    KEY `idx_applicant_time` (`applicant_id`, `create_time`),
    KEY `idx_applicant_receiver` (`applicant_id`, `receiver_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='好友申请表';


-- ---------------------------------------------------------- 1.4 私聊消息表
-- 已读位置在 Redis Hash：im:read:private:position:{convKey}，field=userId，value=会话最大已读消息ID。
-- status 仅保留初始值，查询响应按接收方的 Redis 游标计算：0未读、1已读。
-- 同一会话持有 Redis 锁到数据库事务结束，使 id、seq_no 与提交次序同序。
CREATE TABLE IF NOT EXISTS `im_private_message` (
    `id`           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '私聊消息主键ID',
    `sender_id`    BIGINT   NOT NULL                COMMENT '发送方用户ID',
    `receiver_id`  BIGINT   NOT NULL                COMMENT '接收方用户ID',
    `conv_key`     VARCHAR(64) NOT NULL             COMMENT '双方共享会话键：较小用户ID_较大用户ID',
    `seq_no`       BIGINT   NOT NULL                COMMENT '会话内递增序号，允许回滚空洞',
    `content_type` TINYINT  NOT NULL DEFAULT 1      COMMENT '消息内容类型：1文本，2图片，3文件',
    `content`      TEXT     NOT NULL                COMMENT '消息内容；文本存文本，图片/文件存资源URL',
    `status`       TINYINT  NOT NULL DEFAULT 0      COMMENT '初始未读状态；接收方已读游标存Redis',
    `send_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息发送时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_private_conv_seq` (`conv_key`, `seq_no`),
    KEY `idx_private_conv_time` (`conv_key`, `send_time`),
    KEY `idx_private_read_seq` (`sender_id`, `receiver_id`, `status`, `seq_no`),
    KEY `idx_sender_receiver_time` (`sender_id`, `receiver_id`, `send_time`),
    KEY `idx_receiver_status_time` (`receiver_id`, `status`, `send_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='私聊消息表';


-- ---------------------------------------------------------------- 1.5 群聊表
-- member_count 是冗余计数，由 GroupServiceImpl 用
-- setSql("member_count = member_count + 1") 原子维护。
-- 注意：建群时代码先 setMemberCount(0) 再 +1，因此 DDL 的 DEFAULT 1 实际不生效。
CREATE TABLE IF NOT EXISTS `im_group` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '群聊主键ID',
    `group_name`   VARCHAR(64)  NOT NULL                COMMENT '群名称',
    `avatar`       VARCHAR(255) DEFAULT NULL            COMMENT '群头像地址',
    `description`  VARCHAR(255) DEFAULT NULL            COMMENT '群简介',
    `owner_id`     BIGINT       NOT NULL                COMMENT '群主用户ID',
    `member_count` INT          NOT NULL DEFAULT 1      COMMENT '群成员数量（冗余计数）',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '群创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_owner_id` (`owner_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='群聊表';


-- ------------------------------------------------------------ 1.6 群成员表
-- role 是全库唯一一个 NOT NULL 且无 DEFAULT 的列，代码每次都会显式赋值。
CREATE TABLE IF NOT EXISTS `im_group_member` (
    `id`             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '群成员关系主键ID',
    `group_id`       BIGINT      NOT NULL                COMMENT '群聊ID',
    `user_id`        BIGINT      NOT NULL                COMMENT '成员用户ID',
    `role`           TINYINT     NOT NULL                COMMENT '成员角色：0群主，1普通成员',
    `group_nickname` VARCHAR(32) DEFAULT NULL            COMMENT '群内昵称',
    `create_time`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入群时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_group_role` (`group_id`, `role`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='群成员表';


-- ---------------------------------------------------------- 1.7 群聊消息表
-- 注意：本表的建表语句原本被放在测试数据脚本 07-message_test_data.sql 里，
-- 导致「只跑建表脚本不跑测试数据」时群聊功能会因缺表报 500。此处已归位。
-- 成员个人已读位置在 Redis Hash：im:read:group:position:{groupId}，field=userId，value=最大已读消息ID。
-- status 仅保存初始状态；查询返回的 VO 按当前用户的已读位置计算，不能代表全群已读。
CREATE TABLE IF NOT EXISTS `im_group_message` (
    `id`           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '群聊消息主键ID',
    `sender_id`    BIGINT   NOT NULL                COMMENT '发送方用户ID',
    `group_id`     BIGINT   NOT NULL                COMMENT '群聊ID',
    `seq_no`       BIGINT   NOT NULL                COMMENT '群内递增序号，允许回滚空洞',
    `content_type` TINYINT  NOT NULL DEFAULT 1      COMMENT '消息内容类型：1文本，2图片，3文件',
    `content`      TEXT     NOT NULL                COMMENT '消息内容；文本存文本，图片/文件存资源URL',
    `status`       TINYINT  NOT NULL DEFAULT 0      COMMENT '初始未读状态；成员个人已读位置存Redis',
    `send_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息发送时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_seq` (`group_id`, `seq_no`),
    KEY `idx_group_time` (`group_id`, `send_time`),
    KEY `idx_sender_time` (`sender_id`, `send_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='群聊消息表';


-- ---------------------------------------------------------------- 1.8 文件表
-- md5 用于内容去重，user_id 用于记录每个用户的上传归属和上传时间。
CREATE TABLE IF NOT EXISTS `im_file` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '文件主键ID',
    `user_id`     BIGINT       NOT NULL                COMMENT '上传用户ID',
    `file_name`   VARCHAR(255) NOT NULL                COMMENT '原始文件名',
    `file_path`   VARCHAR(512) NOT NULL                COMMENT '文件访问路径或URL',
    `file_size`   BIGINT       NOT NULL                COMMENT '文件大小，单位字节',
    `md5`         CHAR(32)     NOT NULL                COMMENT '文件MD5，用于去重',
    `upload_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_md5` (`user_id`, `md5`),
    KEY `idx_user_upload_time` (`user_id`, `upload_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='文件表';


-- ---------------------------------------------------------------- 1.9 图片表
-- compressed_image_path 为 NOT NULL，但 ImageServiceImpl 仅在原图大于
-- MAX_COMPRESSED_IMAGE_SIZE(66KB) 时才生成压缩图，小图场景需要注意赋值。
CREATE TABLE IF NOT EXISTS `im_image` (
    `id`                     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '图片主键ID',
    `image_name`             VARCHAR(255) NOT NULL                COMMENT '原始图片名',
    `image_path`             VARCHAR(512) NOT NULL                COMMENT '原图访问路径或URL',
    `compressed_image_path`  VARCHAR(512) NOT NULL                COMMENT '压缩图访问路径或URL',
    `image_size`             BIGINT       NOT NULL                COMMENT '图片大小，单位字节',
    `md5`                    CHAR(32)     NOT NULL                COMMENT '图片MD5，用于去重',
    `upload_time`            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_md5` (`md5`),
    KEY `idx_upload_time` (`upload_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='图片表';


-- ------------------------------------------------------------ 1.10 AI 会话表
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


-- ------------------------------------------------------------ 1.11 AI 消息表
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


-- ------------------------------------------------------------ 1.12 本地消息表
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


-- ############################################################################
-- 第 2 部分：测试数据（DML）
-- ############################################################################
-- 全部使用固定主键 + 先 DELETE 再 INSERT，可反复执行。
-- DELETE 语句刻意带上 id 条件以兼容 MySQL Workbench 的 Safe Update Mode。

-- ------------------------------------------------------ 2.1 基础测试用户
-- 密码均为 BCrypt 密文，已用 BCryptPasswordEncoder 实测验证对应关系：
--   test_user_01 -> 123456      test_user_02 -> 12345678
--   test_user_03 -> abc123456   admin        -> admin123
DELETE FROM `im_user`
WHERE `id` > 0
  AND `username` IN ('test_user_01', 'test_user_02', 'test_user_03', 'admin');

INSERT INTO `im_user` (`id`, `username`, `password`, `nickname`, `avatar`, `gender`, `signature`,
                       `status`, `create_time`, `update_time`)
VALUES (1, 'test_user_01', '$2a$10$h4Hsaw8/xEP47Q/TeylrkeT72mPPCcVCPpLdsqyGqGx0zaH.0fDIK',
        '测试用户01', 'https://example.com/avatar/test-user-01.png', 1, '这是测试账号01', 1,
        '2026-04-22 16:00:00', '2026-04-22 16:00:00'),
       (2, 'test_user_02', '$2a$10$z3H7IaZfiyLOwF6qcmBtzOn2LTcnfn1IDOUf/XzcUd/ATkADgMelG',
        '测试用户02', 'https://example.com/avatar/test-user-02.png', 1, '这是测试账号02', 1,
        '2026-04-22 16:01:00', '2026-04-22 16:01:00'),
       (3, 'test_user_03', '$2a$10$qIueHy9sfmYJX.c5cySNCuzaM0CIeoJekH6WCFFrnl.qT.Gta/hoK',
        '测试用户03', 'https://example.com/avatar/test-user-03.png', 0, '这是测试账号03', 1,
        '2026-04-22 16:02:00', '2026-04-22 16:02:00'),
       (4, 'admin', '$2a$10$dw0JSP2RJwaUTE2QKN0klOe6C94X5AuLpVDe9.BQ904xts6H1T5nW',
        '系统管理员', 'https://example.com/avatar/admin.png', 1, '管理员测试账号', 1,
        '2026-04-22 16:03:00', '2026-04-22 16:03:00');


-- --------------------------------------------------- 2.2 好友关系测试数据
-- 依赖 2.1：用户 1/2/3 必须存在。
-- 好友关系为双向两行：(1,2) 与 (2,1) 成对出现。
DELETE FROM `im_friend`
WHERE `id` > 0
  AND (`user_id`, `friend_id`) IN ((1, 2), (2, 1), (1, 3), (3, 1), (2, 3), (3, 2));

INSERT INTO `im_friend` (`user_id`, `friend_id`, `create_time`)
VALUES (1, 2, '2026-04-29 10:00:00'),
       (2, 1, '2026-04-29 10:00:00'),
       (1, 3, '2026-04-29 10:01:00'),
       (3, 1, '2026-04-29 10:01:00'),
       (2, 3, '2026-04-29 10:02:00'),
       (3, 2, '2026-04-29 10:02:00');


-- ------------------------------------------------- 2.3 消息/群聊测试数据
-- 用户 ID 101/102/103，群 ID 1001/1002。
-- 密码均为 123456（BCrypt 密文已实测验证）。
--   im_msg_alice(101)：群 1001 群主，Bob 的好友
--   im_msg_bob(102)  ：群 1001 成员、群 1002 群主，Alice 的好友
--   im_msg_carol(103)：群 1001 成员，不是 Alice 的好友
--                      （用于验证「非好友不能发私聊」的失败场景）
DELETE FROM `im_private_message`
WHERE `id` > 0
  AND (`sender_id` IN (101, 102, 103) OR `receiver_id` IN (101, 102, 103));

DELETE FROM `im_group_message`
WHERE `id` > 0
  AND (`sender_id` IN (101, 102, 103) OR `group_id` IN (1001, 1002));

DELETE FROM `im_friend`
WHERE `id` > 0
  AND (`user_id` IN (101, 102, 103) OR `friend_id` IN (101, 102, 103));

DELETE FROM `im_group_member`
WHERE `id` > 0
  AND (`group_id` IN (1001, 1002) OR `user_id` IN (101, 102, 103));

DELETE FROM `im_group`
WHERE `id` IN (1001, 1002);

DELETE FROM `im_user`
WHERE `id` > 0
  AND (`id` IN (101, 102, 103)
       OR `username` IN ('im_msg_alice', 'im_msg_bob', 'im_msg_carol'));

INSERT INTO `im_user` (`id`, `username`, `password`, `nickname`, `avatar`, `gender`, `signature`,
                       `status`, `create_time`, `update_time`)
VALUES (101, 'im_msg_alice', '$2a$10$h4Hsaw8/xEP47Q/TeylrkeT72mPPCcVCPpLdsqyGqGx0zaH.0fDIK',
        '消息测试Alice', 'https://example.com/avatar/im-msg-alice.png', 1, '群聊和私聊测试账号 Alice', 1,
        '2026-05-14 09:00:00', '2026-05-14 09:00:00'),
       (102, 'im_msg_bob', '$2a$10$h4Hsaw8/xEP47Q/TeylrkeT72mPPCcVCPpLdsqyGqGx0zaH.0fDIK',
        '消息测试Bob', 'https://example.com/avatar/im-msg-bob.png', 0, '群聊和私聊测试账号 Bob', 1,
        '2026-05-14 09:01:00', '2026-05-14 09:01:00'),
       (103, 'im_msg_carol', '$2a$10$h4Hsaw8/xEP47Q/TeylrkeT72mPPCcVCPpLdsqyGqGx0zaH.0fDIK',
        '消息测试Carol', 'https://example.com/avatar/im-msg-carol.png', 1, '群聊和私聊测试账号 Carol', 1,
        '2026-05-14 09:02:00', '2026-05-14 09:02:00');

-- 仅 Alice 与 Bob 互为好友；Carol 刻意不建立好友关系。
INSERT INTO `im_friend` (`user_id`, `friend_id`, `create_time`)
VALUES (101, 102, '2026-05-14 09:10:00'),
       (102, 101, '2026-05-14 09:10:00');

INSERT INTO `im_group` (`id`, `group_name`, `avatar`, `description`, `owner_id`, `member_count`,
                        `create_time`)
VALUES (1001, '消息测试群', 'https://example.com/group/message-test.png', '用于 JuneIM 群聊接口联调', 101, 3,
        '2026-05-14 09:20:00'),
       (1002, 'Bob测试群', 'https://example.com/group/bob-test.png', '用于测试群权限和退群', 102, 1,
        '2026-05-14 09:21:00');

INSERT INTO `im_group_member` (`group_id`, `user_id`, `role`, `group_nickname`, `create_time`)
VALUES (1001, 101, 0, 'Alice群主', '2026-05-14 09:20:00'),
       (1001, 102, 1, 'Bob成员', '2026-05-14 09:22:00'),
       (1001, 103, 1, 'Carol成员', '2026-05-14 09:23:00'),
       (1002, 102, 0, 'Bob群主', '2026-05-14 09:21:00');

-- 历史私聊消息：status 保留历史兼容值，不参与已读状态计算；Redis 游标缺失时从 0 开始。
INSERT INTO `im_private_message` (`sender_id`, `receiver_id`, `conv_key`, `seq_no`, `content_type`, `content`, `status`,
                                  `send_time`)
VALUES (101, 102, '101_102', 1, 1, 'Alice 发给 Bob 的历史私聊消息 1', 0, '2026-05-14 10:00:00'),
       (102, 101, '101_102', 2, 1, 'Bob 回复 Alice 的历史私聊消息 1', 1, '2026-05-14 10:01:00'),
       (101, 102, '101_102', 3, 1, 'Alice 发给 Bob 的历史私聊消息 2', 0, '2026-05-14 10:02:00');

-- 历史群聊消息
INSERT INTO `im_group_message` (`sender_id`, `group_id`, `seq_no`, `content_type`, `content`, `status`,
                                `send_time`)
VALUES (101, 1001, 1, 1, 'Alice 在消息测试群发送的历史群聊消息', 0, '2026-05-14 10:10:00'),
       (102, 1001, 2, 1, 'Bob 在消息测试群发送的历史群聊消息', 0, '2026-05-14 10:11:00'),
       (103, 1001, 3, 1, 'Carol 在消息测试群发送的历史群聊消息', 0, '2026-05-14 10:12:00'),
       (102, 1002, 1, 1, 'Bob 在自己的测试群发送的历史群聊消息', 0, '2026-05-14 10:13:00');


-- ############################################################################
-- 第 3 部分：自检（执行完可运行下面语句确认）
-- ############################################################################
-- 本脚本合并了两套测试数据集，因此数据量是两者之和：
--   基础测试用户：test_user_01/02/03、admin（4 个）+ 好友关系 6 条
--   消息测试数据：im_msg_alice/bob/carol（3 个）+ 群 2 个 + 群成员 4 条
--                + 好友关系 2 条 + 私聊消息 3 条 + 群聊消息 4 条
--
-- SELECT TABLE_NAME, TABLE_COMMENT
-- FROM information_schema.TABLES
-- WHERE TABLE_SCHEMA = 'june_im' ORDER BY TABLE_NAME;
--   期望 12 张表：im_ai_message, im_ai_session, im_file, im_friend, im_friend_application, im_group,
--   im_group_member, im_group_message, im_image, im_message_outbox, im_private_message, im_user
--
-- SELECT id, username, nickname, gender FROM im_user ORDER BY id;
--   期望 7 个账号：id = 1, 2, 3, 4, 101, 102, 103
--
-- SELECT
--   (SELECT COUNT(*) FROM im_user)            AS users,     -- 期望 7
--   (SELECT COUNT(*) FROM im_friend)          AS friends,   -- 期望 8（6 + 2）
--   (SELECT COUNT(*) FROM im_group)           AS groups,    -- 期望 2
--   (SELECT COUNT(*) FROM im_group_member)    AS members,   -- 期望 4
--   (SELECT COUNT(*) FROM im_private_message) AS priv_msgs, -- 期望 3
--   (SELECT COUNT(*) FROM im_group_message)   AS grp_msgs;  -- 期望 4
--
-- 幂等性：本脚本可重复执行（全部使用 IF NOT EXISTS 与先 DELETE 再 INSERT），
-- 连续执行两次后上述数量不变。
