-- ============================================================
-- AFS-ASC-DSN-CR-001 首版数据库迁移（db_asc）
-- 服务网络模块：tb_service_network（售后网点档案/售后专属状态）
--              tb_service_network_capability（售后服务能力子表）
-- 说明：
--   1. 不建第二套门店基础资料表，dealership_code 关联 EDD-ORG tb_dealership.code（无跨库外键）；
--   2. 公共字段遵循框架 BasePo：description/create_by/create_time/modify_by/modify_time/row_version/row_valid；
--      row_valid 为 AFS 售后档案逻辑删除标记，与 EDD-ORG 门店记录有效性含义不同，不得混用；
--   3. 非破坏性：仅 CREATE TABLE IF NOT EXISTS。
-- ============================================================

CREATE TABLE IF NOT EXISTS `tb_service_network`
(
    `id`                       BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dealership_code`          VARCHAR(64)  NOT NULL COMMENT '稳定门店代码（来自 EDD-ORG tb_dealership.code，全生命周期唯一）',
    `authorization_status`     VARCHAR(16)  NOT NULL DEFAULT 'UNAUTHORIZED' COMMENT '售后授权状态：UNAUTHORIZED/AUTHORIZED/REVOKED',
    `authorization_start_date` DATE                  DEFAULT NULL COMMENT '授权有效期开始日期',
    `authorization_end_date`   DATE                  DEFAULT NULL COMMENT '授权有效期结束日期（含当日）',
    `authorization_granted_at` DATETIME              DEFAULT NULL COMMENT '最近授权时间（事实记录）',
    `authorization_revoked_at` DATETIME              DEFAULT NULL COMMENT '最近撤销时间（事实记录）',
    `display_status`           VARCHAR(16)  NOT NULL DEFAULT 'HIDDEN' COMMENT '对外展示状态：SHOW/HIDDEN',
    `accept_status`            VARCHAR(16)  NOT NULL DEFAULT 'UNAVAILABLE' COMMENT '接单状态：ACCEPTING/PAUSED/UNAVAILABLE',
    `pause_reason`             VARCHAR(255)          DEFAULT NULL COMMENT '暂停接单原因（PAUSED 时必填）',
    `pause_start_time`         DATETIME              DEFAULT NULL COMMENT '暂停接单开始时间（PAUSED 时必填）',
    `description`              VARCHAR(255)          DEFAULT NULL COMMENT '描述（框架 BasePo）',
    `create_by`                VARCHAR(64)           DEFAULT NULL COMMENT '创建者',
    `create_time`              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_by`                VARCHAR(64)           DEFAULT NULL COMMENT '修改者',
    `modify_time`              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    `row_version`              INT          NOT NULL DEFAULT 1 COMMENT '乐观锁版本',
    `row_valid`                TINYINT(1)   NOT NULL DEFAULT 1 COMMENT 'AFS 售后档案有效性（逻辑删除）：0-已删除，1-有效',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_service_network_dealership_code` (`dealership_code`),
    KEY `idx_service_network_display` (`display_status`, `accept_status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '服务网络档案（售后专属状态）';

CREATE TABLE IF NOT EXISTS `tb_service_network_capability`
(
    `id`              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `network_id`      BIGINT      NOT NULL COMMENT '关联 tb_service_network.id',
    `capability_code` VARCHAR(32) NOT NULL COMMENT '售后服务能力编码（字典驱动，^[A-Za-z0-9_-]{1,32}$）',
    `description`     VARCHAR(255)         DEFAULT NULL COMMENT '描述（框架 BasePo）',
    `create_by`       VARCHAR(64)          DEFAULT NULL COMMENT '创建者',
    `create_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_by`       VARCHAR(64)          DEFAULT NULL COMMENT '修改者',
    `modify_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    `row_version`     INT         NOT NULL DEFAULT 1 COMMENT '乐观锁版本',
    `row_valid`       TINYINT(1)  NOT NULL DEFAULT 1 COMMENT '记录有效性（逻辑删除）：0-已删除，1-有效',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_service_network_capability` (`network_id`, `capability_code`),
    KEY `idx_service_network_capability_code` (`capability_code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '服务网络服务能力子表';
