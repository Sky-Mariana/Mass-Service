-- Derived from approved 2026-12-09 SQL. Database must be created by deployment.
-- 01. 公司部门同步缓存：不是另一套组织管理系统。
CREATE TABLE `mass_department` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Mass内部部门ID，对应Java Long',
  `source_system` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '公司组织数据源代码，由集成配置提供',
  `external_department_id` VARCHAR(128) COLLATE utf8mb4_bin NOT NULL COMMENT '源系统不可变部门ID，不使用部门名称关联',
  `parent_department_id` BIGINT NULL COMMENT 'Mass内部父部门ID，顶级部门为空',
  `department_name` VARCHAR(200) NOT NULL COMMENT '同步的部门名称',
  `is_active` TINYINT NOT NULL DEFAULT 1 COMMENT '1有效，0源系统停用；保留历史引用',
  `source_updated_at` DATETIME(3) NULL COMMENT '源系统最近更新时间，UTC；接口未提供则为空',
  `last_synced_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近成功同步时间，UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '记录更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_department_external` (`source_system`, `external_department_id`),
  KEY `idx_department_parent` (`parent_department_id`),
  CONSTRAINT `ck_department_active` CHECK (`is_active` IN (0, 1)),
  CONSTRAINT `fk_department_parent` FOREIGN KEY (`parent_department_id`) REFERENCES `mass_department` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='公司部门同步缓存';

-- 02. 公司用户同步缓存：不保存本地密码、公司密码或明文Token。
CREATE TABLE `mass_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Mass内部用户ID，对应Java Long',
  `source_system` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '公司身份数据源代码',
  `external_user_id` VARCHAR(128) COLLATE utf8mb4_bin NOT NULL COMMENT '源系统不可变用户ID，仅用于公司身份同步；本期登录使用独立凭据表',
  `account_name` VARCHAR(128) NOT NULL COMMENT '公司账号展示值；本期登录名保存在mass_user_credential，不作为公司身份主键',
  `display_name` VARCHAR(100) NOT NULL COMMENT '同步的用户姓名',
  `department_id` BIGINT NULL COMMENT '同步的主要部门ID；不以部门直接推导审批权限',
  `avatar_url` VARCHAR(2048) NULL COMMENT '同步的头像地址，可为空',
  `is_active` TINYINT NOT NULL DEFAULT 1 COMMENT '1有效，0停用；停用用户不得登录或操作',
  `source_updated_at` DATETIME(3) NULL COMMENT '源系统用户更新时间，UTC',
  `last_synced_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近成功同步时间，UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '记录更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_external` (`source_system`, `external_user_id`),
  KEY `idx_user_department` (`department_id`),
  KEY `idx_user_account` (`account_name`),
  CONSTRAINT `ck_user_active` CHECK (`is_active` IN (0, 1)),
  CONSTRAINT `fk_user_department` FOREIGN KEY (`department_id`) REFERENCES `mass_department` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='公司用户身份同步缓存，不保存登录密码';

-- 03. 本期只做用户名密码登录：一个公司用户对应一个Mass登录账号。
--     密码只保存自描述强密码哈希；不建立SSO、第三方登录、注册、找回密码或会话表。
CREATE TABLE `mass_user_credential` (
  `user_id` BIGINT NOT NULL COMMENT '对应公司用户缓存；一人一个Mass登录账号',
  `username` VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT 'Mass登录用户名，区分大小写，禁止首尾空格；全系统唯一',
  `password_hash` VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '自描述强密码哈希，如Argon2id或Spring Security编码格式；禁止明文、MD5或裸SHA',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '凭据创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '凭据更新时间，UTC',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_credential_username` (`username`),
  CONSTRAINT `ck_credential_username` CHECK (CHAR_LENGTH(TRIM(`username`)) > 0 AND `username` = TRIM(`username`)),
  CONSTRAINT `ck_credential_password_hash` CHECK (CHAR_LENGTH(TRIM(`password_hash`)) > 0),
  CONSTRAINT `fk_credential_user` FOREIGN KEY (`user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本期Mass用户名密码登录凭据，仅保存密码哈希';

-- 04. 固定业务角色映射，不扩展为菜单/按钮/通用权限平台。
CREATE TABLE `mass_user_role` (
  `user_id` BIGINT NOT NULL COMMENT 'Mass内部用户ID',
  `role_code` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'PRODUCT_MANAGER产品经理；PRODUCT_LEADER产品Leader；DEVELOPER研发；TESTER测试',
  `last_synced_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '角色映射最近确认时间，UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '授权记录创建时间，UTC',
  PRIMARY KEY (`user_id`, `role_code`),
  KEY `idx_user_role_code` (`role_code`, `user_id`),
  CONSTRAINT `ck_user_role_code` CHECK (`role_code` IN ('PRODUCT_MANAGER', 'PRODUCT_LEADER', 'DEVELOPER', 'TESTER')),
  CONSTRAINT `fk_user_role_user` FOREIGN KEY (`user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='公司身份到Mass固定业务角色的映射';

-- 05. 产线是本期审批归属的必要基础数据，不是项目/研发管理模块。
CREATE TABLE `mass_product_line` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '产线ID',
  `line_code` VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '稳定产线编码',
  `line_name` VARCHAR(100) NOT NULL COMMENT '产线名称',
  `leader_user_id` BIGINT NOT NULL COMMENT '本产线唯一当前产品Leader；应用须验证该用户有效且有PRODUCT_LEADER角色',
  `is_active` TINYINT NOT NULL DEFAULT 1 COMMENT '1有效，0停用；停用后禁止新建需求，历史数据保留',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '记录更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_line_code` (`line_code`),
  KEY `idx_product_line_leader` (`leader_user_id`, `is_active`, `id`),
  CONSTRAINT `ck_product_line_active` CHECK (`is_active` IN (0, 1)),
  CONSTRAINT `fk_product_line_leader` FOREIGN KEY (`leader_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='产线及唯一产品Leader归属';

-- 06. 产线产品成员，用于限定可提需产线；不存在全系统所有需求的默认权限。
CREATE TABLE `mass_product_line_member` (
  `product_line_id` BIGINT NOT NULL COMMENT '产线ID',
  `user_id` BIGINT NOT NULL COMMENT '产线下的产品经理；应用须验证PRODUCT_MANAGER角色',
  `is_active` TINYINT NOT NULL DEFAULT 1 COMMENT '1有效成员，0已移出；重新加入时复用此记录',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '成员映射创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '成员映射更新时间，UTC',
  PRIMARY KEY (`product_line_id`, `user_id`),
  KEY `idx_line_member_user` (`user_id`, `is_active`, `product_line_id`),
  CONSTRAINT `ck_line_member_active` CHECK (`is_active` IN (0, 1)),
  CONSTRAINT `fk_line_member_line` FOREIGN KEY (`product_line_id`) REFERENCES `mass_product_line` (`id`),
  CONSTRAINT `fk_line_member_user` FOREIGN KEY (`user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='产线与产品经理成员映射';

-- 07. 需求当前态：本期不引入草稿、研发中、测试中等新业务状态。
CREATE TABLE `mass_requirement` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '需求ID，重新提需时保持不变',
  `requirement_no` VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '后端生成的唯一展示编号；编号格式为实施约定',
  `product_line_id` BIGINT NOT NULL COMMENT '需求所属产线，决定本期审批归属',
  `applicant_user_id` BIGINT NOT NULL COMMENT '提需产品经理，也是本需求评审结果的唯一可录入人',
  `title` VARCHAR(200) NOT NULL COMMENT '需求名称；供列表和详情识别的补充字段',
  `business_party` VARCHAR(200) NOT NULL COMMENT '业务方名称；本期不独立建立业务方管理模块',
  `business_demand` TEXT NOT NULL COMMENT '业务诉求，纯文本',
  `document_url` VARCHAR(2048) NOT NULL COMMENT '外部需求文档链接，不存放上传附件',
  `expected_launch_start_date` DATE NOT NULL COMMENT '预期上线范围起始业务日期',
  `expected_launch_end_date` DATE NOT NULL COMMENT '预期上线范围结束业务日期',
  `review_scheduled_at` DATETIME(3) NOT NULL COMMENT '提报时录入的首次评审排期，UTC',
  `status` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING_APPROVAL' COMMENT 'PENDING_APPROVAL待审批；REJECTED已驳回；PENDING_REVIEW待首次评审；PENDING_RE_REVIEW待再次评审；REVIEWED已评审',
  `current_submission_no` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '当前提交批次，从1递增；与提交记录在同一事务维护',
  `latest_submitted_at` DATETIME(3) NOT NULL COMMENT '当前提交批次的提交时间，UTC；用于列表倒序',
  `current_review_round_no` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当前评审轮次，未进入评审为0；首次为1，之后递增',
  `last_urged_at` DATETIME(3) NULL COMMENT '最近一次成功加急时间，UTC；按需求维度跨重新提需连续校验30秒间隔',
  `row_version` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁版本；有效业务修改由应用显式加1，不能依靠更新时间代替',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '首次创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_requirement_no` (`requirement_no`),
  KEY `idx_requirement_applicant_status_time` (`applicant_user_id`, `status`, `latest_submitted_at` DESC, `id` DESC),
  KEY `idx_requirement_applicant_time` (`applicant_user_id`, `latest_submitted_at` DESC, `id` DESC),
  KEY `idx_requirement_line_status_time` (`product_line_id`, `status`, `latest_submitted_at` DESC, `id` DESC),
  KEY `idx_requirement_review_time` (`status`, `review_scheduled_at`, `id`),
  CONSTRAINT `ck_requirement_status` CHECK (`status` IN ('PENDING_APPROVAL', 'REJECTED', 'PENDING_REVIEW', 'PENDING_RE_REVIEW', 'REVIEWED')),
  CONSTRAINT `ck_requirement_submission_no` CHECK (`current_submission_no` >= 1),
  CONSTRAINT `ck_requirement_title` CHECK (CHAR_LENGTH(TRIM(`title`)) > 0),
  CONSTRAINT `ck_requirement_business_party` CHECK (CHAR_LENGTH(TRIM(`business_party`)) > 0),
  CONSTRAINT `ck_requirement_business_demand` CHECK (CHAR_LENGTH(TRIM(`business_demand`)) > 0),
  CONSTRAINT `ck_requirement_document_url` CHECK (CHAR_LENGTH(TRIM(`document_url`)) > 0),
  CONSTRAINT `ck_requirement_launch_range` CHECK (`expected_launch_start_date` <= `expected_launch_end_date`),
  CONSTRAINT `ck_requirement_review_stage` CHECK (
    (`status` IN ('PENDING_APPROVAL', 'REJECTED') AND `current_review_round_no` = 0)
    OR (`status` = 'PENDING_REVIEW' AND `current_review_round_no` = 1)
    OR (`status` = 'PENDING_RE_REVIEW' AND `current_review_round_no` >= 2)
    OR (`status` = 'REVIEWED' AND `current_review_round_no` >= 1)
  ),
  CONSTRAINT `fk_requirement_line` FOREIGN KEY (`product_line_id`) REFERENCES `mass_product_line` (`id`),
  CONSTRAINT `fk_requirement_applicant` FOREIGN KEY (`applicant_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='需求当前业务信息与状态';

-- 08. 一次提交对应一次审批。驳回后重新提交，新增下一批次，不覆盖旧审批。
--     本表同时保存审批结果，无须再创建重复的单条审批/批量审批业务表。
CREATE TABLE `mass_requirement_submission` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '提交审批轮次ID',
  `requirement_id` BIGINT NOT NULL COMMENT '所属需求ID',
  `submission_no` INT UNSIGNED NOT NULL COMMENT '该需求第几次提交，从1开始',
  `submitted_by_user_id` BIGINT NOT NULL COMMENT '本批次提交人，应用须保证为需求提需人',
  `assigned_approver_user_id` BIGINT NOT NULL COMMENT '本批次审批人；提交时取所属产线Leader，调整归属时须审计迁移',
  `submitted_at` DATETIME(3) NOT NULL COMMENT '本批次提交时间，UTC',
  `approval_timeout_seconds` INT UNSIGNED NOT NULL DEFAULT 21600 COMMENT '提交时的审批超时阈值快照，默认6小时；来源为后端配置',
  `approval_due_at` DATETIME(3) NOT NULL COMMENT 'submitted_at加本批次阈值，UTC；由服务端在事务中计算',
  `content_snapshot` JSON NOT NULL COMMENT '本次提交的业务字段快照；保留审批依据，不存会话Token或密码',
  `decision` VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING未审批；APPROVED已通过；REJECTED已驳回。此为审批记录状态，不新增需求主状态',
  `decided_by_user_id` BIGINT NULL COMMENT '实际审批人，仅完成审批后填写',
  `decided_at` DATETIME(3) NULL COMMENT '实际审批时间，UTC',
  `rejection_reason` TEXT NULL COMMENT '驳回原因；驳回时必须为非空白纯文本，支持人工粘贴说明',
  `approval_operation_key` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '审批操作关联键；同一次批量操作可共用，不设全局唯一限制',
  `overdue_event_created_at` DATETIME(3) NULL COMMENT '本批次向Leader与提需人生成超时消息的事件入库时间，不代表通知已显示',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '记录更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_submission_requirement_no` (`requirement_id`, `submission_no`),
  KEY `idx_submission_approver_pending_time` (`assigned_approver_user_id`, `decision`, `submitted_at` DESC, `id` DESC),
  KEY `idx_submission_overdue_scan` (`decision`, `overdue_event_created_at`, `approval_due_at`, `id`),
  KEY `idx_submission_submitter` (`submitted_by_user_id`),
  KEY `idx_submission_decider` (`decided_by_user_id`),
  KEY `idx_submission_operation` (`approval_operation_key`),
  CONSTRAINT `ck_submission_no` CHECK (`submission_no` >= 1),
  CONSTRAINT `ck_submission_timeout` CHECK (`approval_timeout_seconds` > 0),
  CONSTRAINT `ck_submission_due` CHECK (`approval_due_at` > `submitted_at`),
  CONSTRAINT `ck_submission_snapshot` CHECK (JSON_TYPE(`content_snapshot`) = 'OBJECT'),
  CONSTRAINT `ck_submission_decision` CHECK (`decision` IN ('PENDING', 'APPROVED', 'REJECTED')),
  CONSTRAINT `ck_submission_decision_fields` CHECK (
    (`decision` = 'PENDING' AND `decided_by_user_id` IS NULL AND `decided_at` IS NULL AND `rejection_reason` IS NULL)
    OR (`decision` = 'APPROVED' AND `decided_by_user_id` IS NOT NULL AND `decided_at` IS NOT NULL AND `rejection_reason` IS NULL)
    OR (`decision` = 'REJECTED' AND `decided_by_user_id` IS NOT NULL AND `decided_at` IS NOT NULL AND `rejection_reason` IS NOT NULL AND CHAR_LENGTH(TRIM(`rejection_reason`)) > 0)
  ),
  CONSTRAINT `ck_submission_decided_time` CHECK (`decided_at` IS NULL OR `decided_at` >= `submitted_at`),
  CONSTRAINT `fk_submission_requirement` FOREIGN KEY (`requirement_id`) REFERENCES `mass_requirement` (`id`),
  CONSTRAINT `fk_submission_submitter` FOREIGN KEY (`submitted_by_user_id`) REFERENCES `mass_user` (`id`),
  CONSTRAINT `fk_submission_approver` FOREIGN KEY (`assigned_approver_user_id`) REFERENCES `mass_user` (`id`),
  CONSTRAINT `fk_submission_decider` FOREIGN KEY (`decided_by_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='每次提交及其唯一审批结果与内容快照';

-- 09. 评审支持任意正整数轮次；结果只允许该需求提需产品经理录入，由Java校验身份。
CREATE TABLE `mass_requirement_review_round` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '评审轮次ID',
  `requirement_id` BIGINT NOT NULL COMMENT '所属需求ID',
  `submission_no` INT UNSIGNED NOT NULL COMMENT '本次评审对应的已审批通过提交批次',
  `round_no` INT UNSIGNED NOT NULL COMMENT '评审轮次：1首次，2第二次，以此类推',
  `scheduled_at` DATETIME(3) NULL COMMENT '本轮评审排期，UTC；后续轮次未排期时可为空',
  `result` VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'NULL尚未录入；PASSED通过；FAILED不通过',
  `result_recorded_by_user_id` BIGINT NULL COMMENT '结果录入人；必须为该需求applicant_user_id，不能按产品角色开放给所有人',
  `result_recorded_at` DATETIME(3) NULL COMMENT '结果录入时间，UTC',
  `result_note` TEXT NULL COMMENT '评审补充说明；不通过原因是否必填尚未确认，数据库暂允许为空',
  `operation_key` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '录入操作的关联键，用于接口重试追踪',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '评审轮次创建时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '评审轮次更新时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_requirement_submission_round` (`requirement_id`, `submission_no`, `round_no`),
  KEY `idx_review_pending_schedule` (`result`, `scheduled_at`, `id`),
  KEY `idx_review_recorder` (`result_recorded_by_user_id`),
  CONSTRAINT `ck_review_round_no` CHECK (`round_no` >= 1),
  CONSTRAINT `ck_review_result` CHECK (`result` IS NULL OR `result` IN ('PASSED', 'FAILED')),
  CONSTRAINT `ck_review_result_fields` CHECK (
    (`result` IS NULL AND `result_recorded_by_user_id` IS NULL AND `result_recorded_at` IS NULL)
    OR (`result` IS NOT NULL AND `result_recorded_by_user_id` IS NOT NULL AND `result_recorded_at` IS NOT NULL)
  ),
  CONSTRAINT `fk_review_submission` FOREIGN KEY (`requirement_id`, `submission_no`) REFERENCES `mass_requirement_submission` (`requirement_id`, `submission_no`),
  CONSTRAINT `fk_review_recorder` FOREIGN KEY (`result_recorded_by_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='需求历次评审结果；失败新增下一轮，通过为终态';

-- 10. 仅记录服务端已接受的加急请求；30秒限频采用需求行锁及last_urged_at条件。
CREATE TABLE `mass_requirement_urge_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '成功加急记录ID',
  `requirement_id` BIGINT NOT NULL COMMENT '需求ID',
  `submission_no` INT UNSIGNED NOT NULL COMMENT '加急时对应的当前提交批次',
  `actor_user_id` BIGINT NOT NULL COMMENT '操作人，必须为该需求提需人',
  `operation_key` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '客户端请求幂等键；同一需求相同键只接受一次',
  `urged_at` DATETIME(3) NOT NULL COMMENT '服务端判定的成功加急时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_urge_requirement_operation` (`requirement_id`, `operation_key`),
  KEY `idx_urge_submission_time` (`requirement_id`, `submission_no`, `urged_at`, `id`),
  KEY `idx_urge_actor` (`actor_user_id`),
  CONSTRAINT `ck_urge_operation_key` CHECK (CHAR_LENGTH(TRIM(`operation_key`)) > 0),
  CONSTRAINT `fk_urge_submission` FOREIGN KEY (`requirement_id`, `submission_no`) REFERENCES `mass_requirement_submission` (`requirement_id`, `submission_no`),
  CONSTRAINT `fk_urge_actor` FOREIGN KEY (`actor_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='已接受的加急记录与请求幂等键';

-- 11. 业务事件历史，同时作为业务通知的唯一事件来源。与业务修改在同一事务提交。
CREATE TABLE `mass_requirement_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '业务事件ID',
  `requirement_id` BIGINT NOT NULL COMMENT '需求ID',
  `submission_no` INT UNSIGNED NOT NULL COMMENT '事件关联的提交批次',
  `review_round_no` INT UNSIGNED NULL COMMENT '评审类事件对应轮次；其他事件可为空',
  `event_key` VARCHAR(150) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '全局唯一业务事件键；超时按提交ID和提醒类型确定，接口事件按请求键及需求确定',
  `event_type` VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SUBMITTED、RESUBMITTED、APPROVED、REJECTED、URGED、APPROVAL_OVERDUE、REVIEW_PASSED、REVIEW_FAILED、APPROVER_CHANGED',
  `actor_user_id` BIGINT NULL COMMENT '用户操作人；系统超时任务产生的事件为空',
  `status_before` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '变更前需求状态；首次提交可为空',
  `status_after` VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '事件完成后的需求状态；加急和超时不改变主状态',
  `detail` JSON NULL COMMENT '最小必要的事件补充上下文，不存密码、Token或无关个人资料',
  `occurred_at` DATETIME(3) NOT NULL COMMENT '服务端业务事件发生时间，UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '事件记录入库时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_requirement_event_key` (`event_key`),
  KEY `idx_event_requirement_time` (`requirement_id`, `occurred_at`, `id`),
  KEY `idx_event_submission` (`requirement_id`, `submission_no`, `id`),
  KEY `idx_event_actor` (`actor_user_id`),
  CONSTRAINT `ck_event_key` CHECK (CHAR_LENGTH(TRIM(`event_key`)) > 0),
  CONSTRAINT `ck_event_type` CHECK (`event_type` IN ('SUBMITTED', 'RESUBMITTED', 'APPROVED', 'REJECTED', 'URGED', 'APPROVAL_OVERDUE', 'REVIEW_PASSED', 'REVIEW_FAILED', 'APPROVER_CHANGED')),
  CONSTRAINT `ck_event_status_before` CHECK (`status_before` IS NULL OR `status_before` IN ('PENDING_APPROVAL', 'REJECTED', 'PENDING_REVIEW', 'PENDING_RE_REVIEW', 'REVIEWED')),
  CONSTRAINT `ck_event_status_after` CHECK (`status_after` IN ('PENDING_APPROVAL', 'REJECTED', 'PENDING_REVIEW', 'PENDING_RE_REVIEW', 'REVIEWED')),
  CONSTRAINT `ck_event_review_no` CHECK (`review_round_no` IS NULL OR `review_round_no` >= 1),
  CONSTRAINT `ck_event_detail` CHECK (`detail` IS NULL OR JSON_TYPE(`detail`) = 'OBJECT'),
  CONSTRAINT `fk_event_submission` FOREIGN KEY (`requirement_id`, `submission_no`) REFERENCES `mass_requirement_submission` (`requirement_id`, `submission_no`),
  CONSTRAINT `fk_event_actor` FOREIGN KEY (`actor_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='需求操作历史和可去重业务事件';

-- 12. 按接收人保存的站内消息。一个事件发给多个人时，每个人有独立已读状态。
CREATE TABLE `mass_notification` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '接收人消息ID',
  `event_id` BIGINT NOT NULL COMMENT '来源业务事件；通过事件关联需求和通知类型',
  `recipient_user_id` BIGINT NOT NULL COMMENT '接收人ID；查询和已读操作必须校验当前用户',
  `title` VARCHAR(160) NOT NULL COMMENT '消息标题快照',
  `body` TEXT NOT NULL COMMENT '消息正文快照；不等同于需求完整信息',
  `read_at` DATETIME(3) NULL COMMENT 'NULL为未读；否则为首次标记已读时间，UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '消息生成时间，UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notification_event_recipient` (`event_id`, `recipient_user_id`),
  KEY `idx_notification_recipient_time` (`recipient_user_id`, `created_at` DESC, `id` DESC),
  KEY `idx_notification_recipient_unread` (`recipient_user_id`, `read_at`, `created_at` DESC, `id` DESC),
  CONSTRAINT `ck_notification_title` CHECK (CHAR_LENGTH(TRIM(`title`)) > 0),
  CONSTRAINT `ck_notification_body` CHECK (CHAR_LENGTH(TRIM(`body`)) > 0),
  CONSTRAINT `fk_notification_event` FOREIGN KEY (`event_id`) REFERENCES `mass_requirement_event` (`id`),
  CONSTRAINT `fk_notification_recipient` FOREIGN KEY (`recipient_user_id`) REFERENCES `mass_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='每个接收人的站内消息及已读状态';

-- 13. 本期客户端实时推送的事务发件箱，一条站内消息最多一条投递任务。
--     SENT仅表示后端已向客户端消息通道发送，不表示OS通知已显示或用户已看到。
--     邮件、飞书、短信投递不属于本次建表范围；离线仍以站内消息为准。
CREATE TABLE `mass_notification_delivery` (
  `notification_id` BIGINT NOT NULL COMMENT '站内消息ID，同时是投递任务主键',
  `dispatch_status` VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'QUEUED' COMMENT 'QUEUED等待；IN_FLIGHT已认领；SENT已发往客户端通道；FAILED重试耗尽待处理',
  `attempt_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '实际发送尝试次数；上限由Java配置',
  `next_attempt_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '下次可重试时间，UTC',
  `locked_by` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '认领任务的服务实例或工作者标识',
  `lease_expires_at` DATETIME(3) NULL COMMENT '认领租约到期时间，UTC，用于宕机恢复',
  `dispatched_at` DATETIME(3) NULL COMMENT '成功发往客户端通道的时间，UTC，不是已读时间',
  `last_error` VARCHAR(1000) NULL COMMENT '最后一次失败的脱敏原因，不记录凭据',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '任务入库时间，UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '任务更新时间，UTC',
  PRIMARY KEY (`notification_id`),
  KEY `idx_delivery_ready` (`dispatch_status`, `next_attempt_at`, `notification_id`),
  KEY `idx_delivery_lease` (`dispatch_status`, `lease_expires_at`, `notification_id`),
  CONSTRAINT `ck_delivery_status` CHECK (`dispatch_status` IN ('QUEUED', 'IN_FLIGHT', 'SENT', 'FAILED')),
  CONSTRAINT `ck_delivery_sent_fields` CHECK (
    (`dispatch_status` = 'SENT' AND `dispatched_at` IS NOT NULL)
    OR (`dispatch_status` <> 'SENT' AND `dispatched_at` IS NULL)
  ),
  CONSTRAINT `ck_delivery_lease_fields` CHECK (
    (`dispatch_status` = 'IN_FLIGHT' AND `locked_by` IS NOT NULL AND `lease_expires_at` IS NOT NULL)
    OR (`dispatch_status` <> 'IN_FLIGHT' AND `locked_by` IS NULL AND `lease_expires_at` IS NULL)
  ),
  CONSTRAINT `fk_delivery_notification` FOREIGN KEY (`notification_id`) REFERENCES `mass_notification` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='客户端推送事务发件箱与重试租约';

-- 不为current_submission_no添加循环外键：创建需求与首个提交批次必须在同一事务完成。
-- 主表当前批次/评审轮次与历史记录的一致性、角色权限、跨表状态流转由Java事务校验。
-- 外键默认RESTRICT，不级联删除历史数据；本期不提供需求物理删除业务。
-- 未建：项目、研发任务、测试用例、缺陷、验收、上线、附件、会议、投票、SSO、第三方登录、会话表。
