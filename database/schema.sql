-- ============================================================
--  桂林智慧旅游服务平台 · 数据库概要设计
--  DBMS   : MySQL 8.0 (InnoDB)
--  字符集 : utf8mb4 / utf8mb4_general_ci
--  说明   : 1) 主键统一使用 BIGINT UNSIGNED，演示环境用自增，
--             生产环境可替换为雪花 ID（分布式部署不冲突）
--           2) 业务表带 created_at / updated_at，需要软删的表带 is_deleted
--           3) 金额 DECIMAL(10,2)，比例 DECIMAL(5,2)，坐标 DECIMAL(10,6)
--           4) 敏感字段只存哈希或密文，不存明文
--  执行   : mysql -uroot -p < schema.sql
-- ============================================================

DROP DATABASE IF EXISTS `guilin_smart_tourism`;
CREATE DATABASE `guilin_smart_tourism`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;
USE `guilin_smart_tourism`;


-- ============================================================
-- @domain 一、用户与权限域 | 统一账号、角色分级、权限点与登录审计
-- ============================================================

DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` VARCHAR(64) NOT NULL COMMENT '登录名（小程序端为 openid 映射串，后台端为工号）',
  `nickname` VARCHAR(64) DEFAULT NULL COMMENT '昵称',
  `real_name` VARCHAR(32) DEFAULT NULL COMMENT '真实姓名',
  `phone` VARCHAR(20) DEFAULT NULL COMMENT '手机号（加密存储）',
  `id_card_hash` VARCHAR(64) DEFAULT NULL COMMENT '身份证号哈希（用于区块链存证，不存明文）',
  `avatar_url` VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
  `password` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '登录密码（BCrypt 哈希，仅后台账号使用）',
  `user_type` TINYINT NOT NULL DEFAULT 1 COMMENT '用户类型 1游客 2平台管理员 3景区管理员 4商户 5农户',
  `open_id` VARCHAR(64) DEFAULT NULL COMMENT '微信 openid（加密存储）',
  `union_id` VARCHAR(64) DEFAULT NULL COMMENT '微信 unionid（加密存储）',
  `gender` TINYINT DEFAULT NULL COMMENT '性别 0未知 1男 2女',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0禁用 1正常 2待激活',
  `register_source` TINYINT DEFAULT NULL COMMENT '注册来源 1微信小程序 2管理后台 3平台导入',
  `last_login_at` DATETIME DEFAULT NULL COMMENT '最近登录时间',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除 0未删除 1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  KEY `idx_phone` (`phone`),
  KEY `idx_type_status` (`user_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户账号（游客/管理员/商户农户统一账号）';

DROP TABLE IF EXISTS `sys_role`;
CREATE TABLE `sys_role` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_code` VARCHAR(32) NOT NULL COMMENT '角色编码，如 PLATFORM_ADMIN / SPOT_ADMIN / MERCHANT / FARMER / TOURIST',
  `role_name` VARCHAR(32) NOT NULL COMMENT '角色名称',
  `role_level` TINYINT NOT NULL DEFAULT 0 COMMENT '角色层级 1平台级 2景区级 3商户农户级 4游客级',
  `description` VARCHAR(255) DEFAULT NULL COMMENT '角色说明',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统角色';

DROP TABLE IF EXISTS `sys_user_role`;
CREATE TABLE `sys_user_role` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '用户ID',
  `role_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '角色ID',
  `data_scope` TINYINT NOT NULL DEFAULT 0 COMMENT '数据范围 1全平台 2本景区 3本店铺 4仅本人',
  `scope_spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '数据范围为 2本景区 时绑定的景区ID',
  `scope_owner_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '数据范围为 3本店铺 时绑定的商户或农户ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id_role_id` (`user_id`, `role_id`),
  KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户角色关联（含数据权限范围）';

DROP TABLE IF EXISTS `sys_permission`;
CREATE TABLE `sys_permission` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `perm_code` VARCHAR(64) NOT NULL COMMENT '权限编码，如 flow:monitor:view / order:audit',
  `perm_name` VARCHAR(64) NOT NULL COMMENT '权限名称',
  `module` VARCHAR(32) NOT NULL COMMENT '所属模块 dashboard/flow/profile/merchant/content/security',
  `perm_type` TINYINT NOT NULL DEFAULT 0 COMMENT '权限类型 1菜单 2按钮 3接口',
  `parent_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父权限ID，0为顶级',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm_code` (`perm_code`),
  KEY `idx_module` (`module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='权限点';

DROP TABLE IF EXISTS `sys_role_permission`;
CREATE TABLE `sys_role_permission` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '角色ID',
  `permission_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '权限ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_id_permission_id` (`role_id`, `permission_id`),
  KEY `idx_permission_id` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色权限关联';

DROP TABLE IF EXISTS `sys_login_log`;
CREATE TABLE `sys_login_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '用户ID（失败时可能为空）',
  `login_name` VARCHAR(64) DEFAULT NULL COMMENT '登录名',
  `login_type` TINYINT NOT NULL DEFAULT 0 COMMENT '登录端 1微信小程序 2管理后台',
  `login_ip` VARCHAR(45) DEFAULT NULL COMMENT '登录IP（兼容 IPv6）',
  `user_agent` VARCHAR(255) DEFAULT NULL COMMENT '客户端 UA',
  `login_result` TINYINT NOT NULL DEFAULT 0 COMMENT '登录结果 0失败 1成功',
  `fail_reason` VARCHAR(128) DEFAULT NULL COMMENT '失败原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_id_created_at` (`user_id`, `created_at`),
  KEY `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='登录日志';


DROP TABLE IF EXISTS `sys_config`;
CREATE TABLE `sys_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key` VARCHAR(64) NOT NULL COMMENT '配置键，如 commission.default / mini.banner',
  `config_value` VARCHAR(1000) DEFAULT NULL COMMENT '配置值（JSON 或纯文本）',
  `config_group` VARCHAR(32) NOT NULL DEFAULT 'basic' COMMENT '分组 basic/mini/commission/notice',
  `config_name` VARCHAR(64) NOT NULL COMMENT '配置名称',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '说明',
  `updated_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '最后修改人',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`),
  KEY `idx_group` (`config_group`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台基础配置（轮播图、联系方式、默认佣金等）';


DROP TABLE IF EXISTS `sys_message`;
CREATE TABLE `sys_message` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `title` VARCHAR(128) NOT NULL COMMENT '消息标题',
  `content` VARCHAR(1000) DEFAULT NULL COMMENT '消息内容',
  `msg_type` TINYINT NOT NULL DEFAULT 1 COMMENT '消息类型 1景区限流 2助农上新 3系统通知 4订单提醒',
  `target_type` TINYINT NOT NULL DEFAULT 1 COMMENT '推送对象 1全部游客 2指定景区游客 3指定用户',
  `target_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'target_type=2 时为景区ID，=3 时为用户ID',
  `sender_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '发送人（后台账号）',
  `sender_name` VARCHAR(32) DEFAULT NULL COMMENT '发送人名称',
  `sent_count` INT NOT NULL DEFAULT 0 COMMENT '推送触达人数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0草稿 1已发送',
  `sent_at` DATETIME DEFAULT NULL COMMENT '发送时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_type` (`msg_type`),
  KEY `idx_sent` (`sent_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='小程序消息推送记录';


-- ============================================================
-- @domain 二、景区与内容域 | 景区、分区、景点地形属性、乡村资源与资讯
-- ============================================================

DROP TABLE IF EXISTS `scenic_spot`;
CREATE TABLE `scenic_spot` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `spot_code` VARCHAR(32) NOT NULL COMMENT '景区编码',
  `spot_name` VARCHAR(64) NOT NULL COMMENT '景区名称，如 阳朔遇龙河景区',
  `region_code` VARCHAR(12) DEFAULT NULL COMMENT '行政区划代码',
  `region_name` VARCHAR(64) DEFAULT NULL COMMENT '所属区县，如 阳朔县',
  `address` VARCHAR(255) DEFAULT NULL COMMENT '详细地址',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  `spot_level` VARCHAR(16) DEFAULT NULL COMMENT '景区等级，如 5A / 4A',
  `max_capacity` INT NOT NULL DEFAULT 0 COMMENT '最大承载量（人）',
  `warn_capacity` INT NOT NULL DEFAULT 0 COMMENT '客流预警阈值（人）',
  `open_time` TIME DEFAULT NULL COMMENT '开园时间',
  `close_time` TIME DEFAULT NULL COMMENT '闭园时间',
  `ticket_phone` VARCHAR(32) DEFAULT NULL COMMENT '咨询电话',
  `cover_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '封面素材ID',
  `intro` TEXT DEFAULT NULL COMMENT '景区简介',
  `terrain_desc` VARCHAR(255) DEFAULT NULL COMMENT '地形特征描述（用于路线规划约束）',
  `is_pilot` TINYINT NOT NULL DEFAULT 0 COMMENT '是否试点景区 0否 1是',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1运营中',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spot_code` (`spot_code`),
  KEY `idx_region` (`region_code`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='景区基础信息';

DROP TABLE IF EXISTS `spot_zone`;
CREATE TABLE `spot_zone` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `spot_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属景区ID',
  `zone_code` VARCHAR(32) NOT NULL COMMENT '分区编码',
  `zone_name` VARCHAR(64) NOT NULL COMMENT '分区名称，如 入口带 / 河岸带 / 核心区',
  `zone_type` TINYINT NOT NULL DEFAULT 2 COMMENT '分区类型 1入园口 2核心游览区 3水域河岸 4外围配套区',
  `capacity` INT NOT NULL DEFAULT 0 COMMENT '分区最大容纳人数',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '分区中心经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '分区中心纬度',
  `heat_row` TINYINT DEFAULT NULL COMMENT '热力图行号（前端网格展示用）',
  `heat_col` TINYINT DEFAULT NULL COMMENT '热力图列号（前端网格展示用）',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spot_zone` (`spot_id`, `zone_code`),
  KEY `idx_spot` (`spot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='景区分区（客流热力图网格单元）';

DROP TABLE IF EXISTS `attraction`;
CREATE TABLE `attraction` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `attr_code` VARCHAR(32) NOT NULL COMMENT '景点编码',
  `attr_name` VARCHAR(64) NOT NULL COMMENT '景点名称，如 象鼻山 / 相公山日出机位',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属景区ID（独立景点可为空）',
  `zone_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属分区ID',
  `attr_type` TINYINT NOT NULL DEFAULT 1 COMMENT '景点类型 1自然景观 2人文古迹 3体验项目 4餐饮 5住宿 6观景机位',
  `region_name` VARCHAR(64) DEFAULT NULL COMMENT '所属区县',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  `ticket_price` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '门票价格（元）',
  `suggest_minutes` INT NOT NULL DEFAULT 60 COMMENT '建议游览时长（分钟）',
  `open_time` TIME DEFAULT NULL COMMENT '开放时间',
  `close_time` TIME DEFAULT NULL COMMENT '关闭时间',
  `best_time_desc` VARCHAR(128) DEFAULT NULL COMMENT '最佳游览时段说明',
  `cover_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '封面素材ID',
  `intro` TEXT DEFAULT NULL COMMENT '景点介绍',
  `tags` JSON DEFAULT NULL COMMENT '标签，如 ["亲子","摄影","无爬升"]',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_attr_code` (`attr_code`),
  KEY `idx_spot_zone` (`spot_id`, `zone_id`),
  KEY `idx_type` (`attr_type`),
  KEY `idx_geo` (`longitude`, `latitude`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='景点 / 点位信息';

DROP TABLE IF EXISTS `attraction_terrain`;
CREATE TABLE `attraction_terrain` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `attraction_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '景点ID（一对一）',
  `climb_height` INT NOT NULL DEFAULT 0 COMMENT '累计爬升（米）',
  `step_count` INT NOT NULL DEFAULT 0 COMMENT '台阶数量',
  `walk_distance` DECIMAL(6,2) NOT NULL DEFAULT 0.00 COMMENT '步行距离（公里）',
  `slope_level` TINYINT NOT NULL DEFAULT 1 COMMENT '坡度等级 1平缓 2一般 3较陡 4陡峭',
  `difficulty` TINYINT NOT NULL DEFAULT 1 COMMENT '体力强度 1-5 级',
  `has_ramp` TINYINT NOT NULL DEFAULT 0 COMMENT '是否有缓坡绕行路线 0无 1有',
  `wheelchair_ok` TINYINT NOT NULL DEFAULT 0 COMMENT '是否适合轮椅通行 0否 1是',
  `elder_friendly` TINYINT NOT NULL DEFAULT 1 COMMENT '是否适合老年游客 0否 1是',
  `child_friendly` TINYINT NOT NULL DEFAULT 1 COMMENT '是否适合亲子 0否 1是',
  `signal_level` TINYINT NOT NULL DEFAULT 2 COMMENT '通信信号强度 1弱 2一般 3良好（用于弱网提示）',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '地形提示文案，如 台阶较陡，建议选择缓坡线路',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_attraction` (`attraction_id`),
  KEY `idx_difficulty` (`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='景点地形与体力属性（遗传算法地形约束数据源）';

DROP TABLE IF EXISTS `rural_resource`;
CREATE TABLE `rural_resource` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `resource_code` VARCHAR(32) NOT NULL COMMENT '乡村资源编码',
  `resource_name` VARCHAR(64) NOT NULL COMMENT '资源名称，如 龙脊壮寨农事体验点',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景区ID（可为空）',
  `county` VARCHAR(32) DEFAULT NULL COMMENT '所属县区，如 龙胜各族自治县',
  `town` VARCHAR(32) DEFAULT NULL COMMENT '所属乡镇',
  `village` VARCHAR(32) DEFAULT NULL COMMENT '所属村',
  `resource_type` TINYINT NOT NULL DEFAULT 1 COMMENT '资源类型 1农事体验 2非遗手作 3乡村民宿 4采摘园 5农产品基地',
  `host_farmer_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '主理农户ID',
  `farmer_count` INT NOT NULL DEFAULT 0 COMMENT '联营农户数量',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  `price_from` DECIMAL(10,2) DEFAULT NULL COMMENT '起步价格（元/人）',
  `cover_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '封面素材ID',
  `intro` TEXT DEFAULT NULL COMMENT '资源介绍',
  `best_season` VARCHAR(64) DEFAULT NULL COMMENT '最佳体验季节',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1已发布 2待完善',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_resource_code` (`resource_code`),
  KEY `idx_county` (`county`),
  KEY `idx_type` (`resource_type`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='乡村旅游资源点位';

DROP TABLE IF EXISTS `content_article`;
CREATE TABLE `content_article` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `title` VARCHAR(128) NOT NULL COMMENT '资讯标题',
  `category` TINYINT NOT NULL DEFAULT 1 COMMENT '分类 1景区公告 2客流提示 3乡村文旅 4出行提示 5活动推广',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景区ID',
  `cover_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '封面素材ID',
  `summary` VARCHAR(255) DEFAULT NULL COMMENT '摘要',
  `content` MEDIUMTEXT DEFAULT NULL COMMENT '正文内容（富文本）',
  `tags` JSON DEFAULT NULL COMMENT '标签数组',
  `author_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '发布人ID',
  `publish_status` TINYINT NOT NULL DEFAULT 0 COMMENT '发布状态 0草稿 1已发布 2已下架',
  `is_top` TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶',
  `published_at` DATETIME DEFAULT NULL COMMENT '发布时间',
  `view_count` INT NOT NULL DEFAULT 0 COMMENT '阅读量',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_category_status` (`category`, `publish_status`),
  KEY `idx_published` (`published_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='旅游资讯内容';

DROP TABLE IF EXISTS `media_asset`;
CREATE TABLE `media_asset` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `file_name` VARCHAR(128) NOT NULL COMMENT '原始文件名',
  `file_url` VARCHAR(500) NOT NULL COMMENT '文件访问地址（对象存储）',
  `file_type` TINYINT NOT NULL DEFAULT 0 COMMENT '文件类型 1图片 2视频 3地图瓦片包 4文档',
  `mime_type` VARCHAR(64) DEFAULT NULL COMMENT 'MIME 类型',
  `file_size` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
  `biz_type` VARCHAR(32) DEFAULT NULL COMMENT '业务类型 spot/attraction/rural/article/product',
  `biz_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '业务数据ID',
  `uploader_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '上传人ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_biz_type_biz_id` (`biz_type`, `biz_id`),
  KEY `idx_file_type` (`file_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='素材库（图片 / 视频 / 离线地图包）';


-- ============================================================
-- @domain 三、硬件感知与客流域 | 设备心跳、原始采集、客流统计、热力与预警
-- ============================================================

DROP TABLE IF EXISTS `device`;
CREATE TABLE `device` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` VARCHAR(64) NOT NULL COMMENT '设备编码（唯一，硬件上报使用）',
  `device_name` VARCHAR(64) NOT NULL COMMENT '设备名称，如 入口广场·客流摄像头',
  `device_type` TINYINT NOT NULL DEFAULT 1 COMMENT '设备类型 1客流摄像头 2定位基站 3边缘缓存节点',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属景区ID',
  `zone_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属分区ID',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '安装经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '安装纬度',
  `ip_address` VARCHAR(45) DEFAULT NULL COMMENT '设备 IP',
  `mac_address` VARCHAR(32) DEFAULT NULL COMMENT '设备 MAC',
  `firmware_version` VARCHAR(32) DEFAULT NULL COMMENT '固件版本',
  `cover_radius` INT DEFAULT NULL COMMENT '覆盖半径（米，定位基站用）',
  `accuracy` DECIMAL(5,2) DEFAULT NULL COMMENT '定位精度（米）',
  `install_time` DATETIME DEFAULT NULL COMMENT '安装时间',
  `online_status` TINYINT NOT NULL DEFAULT 0 COMMENT '在线状态 0离线 1在线 2弱网缓存',
  `last_heartbeat_at` DATETIME DEFAULT NULL COMMENT '最近心跳时间',
  `cache_pending_count` INT NOT NULL DEFAULT 0 COMMENT '本地待补传记录数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态 0停用 1启用',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_code` (`device_code`),
  KEY `idx_spot_zone` (`spot_id`, `zone_id`),
  KEY `idx_online` (`online_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='硬件感知设备（摄像头 / 定位基站 / 边缘缓存节点）';

DROP TABLE IF EXISTS `device_status_log`;
CREATE TABLE `device_status_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '设备ID',
  `online_status` TINYINT NOT NULL DEFAULT 0 COMMENT '在线状态 0离线 1在线 2弱网缓存',
  `signal_strength` INT DEFAULT NULL COMMENT '信号强度（dBm）',
  `cache_pending_count` INT NOT NULL DEFAULT 0 COMMENT '待补传记录数',
  `cpu_usage` DECIMAL(5,2) DEFAULT NULL COMMENT 'CPU 使用率 %',
  `report_at` DATETIME NOT NULL COMMENT '上报时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
  PRIMARY KEY (`id`),
  KEY `idx_device_id_report_at` (`device_id`, `report_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='设备状态心跳日志（按月归档）';

DROP TABLE IF EXISTS `traffic_raw_record`;
CREATE TABLE `traffic_raw_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '采集设备ID',
  `spot_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '景区ID',
  `zone_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '分区ID',
  `record_type` TINYINT NOT NULL DEFAULT 1 COMMENT '记录类型 1人脸客流计数 2定位轨迹点 3探针信号',
  `device_record_id` VARCHAR(64) NOT NULL COMMENT '设备本地记录ID（幂等去重用）',
  `visitor_count` INT NOT NULL DEFAULT 0 COMMENT '本次记录客流计数',
  `collect_time` DATETIME NOT NULL COMMENT '设备采集时间',
  `upload_time` DATETIME DEFAULT NULL COMMENT '上云时间',
  `is_cached` TINYINT NOT NULL DEFAULT 0 COMMENT '是否弱网本地缓存后补传 0否 1是',
  `sync_status` TINYINT NOT NULL DEFAULT 1 COMMENT '同步状态 0待同步 1已同步 2同步失败',
  `payload` JSON DEFAULT NULL COMMENT '原始报文（结构化后的补充字段）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_record` (`device_id`, `device_record_id`),
  KEY `idx_spot_time` (`spot_id`, `collect_time`),
  KEY `idx_sync` (`sync_status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客流原始采集记录（含弱网补传数据，按周分区归档）';

DROP TABLE IF EXISTS `traffic_flow_stat`;
CREATE TABLE `traffic_flow_stat` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `spot_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '景区ID',
  `zone_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '分区ID（景区级统计时为空）',
  `stat_date` DATE NOT NULL COMMENT '统计日期',
  `stat_hour` TINYINT NOT NULL DEFAULT 0 COMMENT '统计小时 0-23',
  `in_count` INT NOT NULL DEFAULT 0 COMMENT '入园人数',
  `out_count` INT NOT NULL DEFAULT 0 COMMENT '出园人数',
  `current_count` INT NOT NULL DEFAULT 0 COMMENT '在园人数',
  `peak_count` INT NOT NULL DEFAULT 0 COMMENT '小时峰值人数',
  `capacity_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '承载率 %',
  `data_source` TINYINT NOT NULL DEFAULT 1 COMMENT '数据来源 1硬件采集 2模型预估 3人工填报',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spot_zone_hour` (`spot_id`, `zone_id`, `stat_date`, `stat_hour`),
  KEY `idx_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客流统计（小时级，管理端趋势图数据源）';

DROP TABLE IF EXISTS `traffic_heat_stat`;
CREATE TABLE `traffic_heat_stat` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `spot_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '景区ID',
  `zone_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '分区ID',
  `stat_date` DATE NOT NULL COMMENT '统计日期',
  `stat_hour` TINYINT NOT NULL DEFAULT 0 COMMENT '统计小时',
  `people_count` INT NOT NULL DEFAULT 0 COMMENT '该点位人数',
  `heat_score` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '热力值 0-100',
  `density_level` TINYINT NOT NULL DEFAULT 1 COMMENT '密度等级 1宽松 2适中 3偏高 4拥挤',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_zone_hour` (`zone_id`, `stat_date`, `stat_hour`),
  KEY `idx_spot_date` (`spot_id`, `stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客流热力分布统计（管理端热力图数据源）';

DROP TABLE IF EXISTS `traffic_alert`;
CREATE TABLE `traffic_alert` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `spot_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '景区ID',
  `zone_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '分区ID',
  `alert_type` TINYINT NOT NULL DEFAULT 1 COMMENT '预警类型 1承载率预警 2设备离线 3人流拥堵 4预计峰值',
  `alert_level` TINYINT NOT NULL DEFAULT 1 COMMENT '预警等级 1蓝色 2黄色 3橙色 4红色',
  `alert_title` VARCHAR(128) NOT NULL COMMENT '预警标题',
  `alert_content` VARCHAR(500) DEFAULT NULL COMMENT '预警内容',
  `threshold_value` DECIMAL(10,2) DEFAULT NULL COMMENT '阈值',
  `actual_value` DECIMAL(10,2) DEFAULT NULL COMMENT '实际值',
  `suggest_action` VARCHAR(500) DEFAULT NULL COMMENT '分流建议',
  `handle_status` TINYINT NOT NULL DEFAULT 0 COMMENT '处理状态 0待处理 1处理中 2已处理 3已忽略',
  `handler_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '处理人ID',
  `handled_at` DATETIME DEFAULT NULL COMMENT '处理时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_spot_status` (`spot_id`, `handle_status`),
  KEY `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客流预警与调度指令';


-- ============================================================
-- @domain 四、游客与画像域 | 行为埋点、画像聚合与标签字典
-- ============================================================

DROP TABLE IF EXISTS `visitor_behavior_event`;
CREATE TABLE `visitor_behavior_event` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '用户ID（未登录可为空）',
  `session_id` VARCHAR(64) DEFAULT NULL COMMENT '会话ID',
  `event_type` TINYINT NOT NULL DEFAULT 0 COMMENT '事件类型 1浏览 2搜索 3生成路线 4下单 5分享 6收藏 7离线切换',
  `biz_type` VARCHAR(32) DEFAULT NULL COMMENT '业务类型 spot/attraction/rural/product/route',
  `biz_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '业务数据ID',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景区ID',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '发生位置经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '发生位置纬度',
  `device_type` VARCHAR(32) DEFAULT NULL COMMENT '设备型号',
  `page_path` VARCHAR(128) DEFAULT NULL COMMENT '页面路径',
  `stay_seconds` INT DEFAULT NULL COMMENT '停留时长（秒）',
  `event_time` DATETIME NOT NULL COMMENT '事件发生时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_id_event_time` (`user_id`, `event_time`),
  KEY `idx_event_type_event_time` (`event_type`, `event_time`),
  KEY `idx_spot_id` (`spot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='游客行为埋点（画像分析原始数据，按周分区归档）';

DROP TABLE IF EXISTS `visitor_portrait`;
CREATE TABLE `visitor_portrait` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '用户ID',
  `stat_period` VARCHAR(16) NOT NULL COMMENT '统计周期，如 2026-09',
  `gender` TINYINT DEFAULT NULL COMMENT '性别 0未知 1男 2女',
  `age_range` VARCHAR(16) DEFAULT NULL COMMENT '年龄段，如 31-45',
  `age_value` TINYINT DEFAULT NULL COMMENT '估算年龄',
  `source_province` VARCHAR(32) DEFAULT NULL COMMENT '来源省份',
  `source_city` VARCHAR(32) DEFAULT NULL COMMENT '来源城市',
  `travel_type` TINYINT DEFAULT NULL COMMENT '出行类型 1独自 2亲子 3情侣 4朋友结伴 5团队',
  `persona_type` TINYINT DEFAULT NULL COMMENT '人群标签 1普通游客 2摄影爱好者 3亲子家庭 4老年游客 5徒步爱好者',
  `power_level` TINYINT DEFAULT NULL COMMENT '体力偏好 1轻松 2适中 3较强',
  `crowd_sensitive` DECIMAL(4,2) DEFAULT NULL COMMENT '人流敏感度 0-1，越高越倾向错峰',
  `prefer_attraction_ids` JSON DEFAULT NULL COMMENT '偏好景点ID数组',
  `prefer_categories` JSON DEFAULT NULL COMMENT '偏好品类，如 ["山水观光","乡村体验"]',
  `tag_codes` JSON DEFAULT NULL COMMENT '画像标签编码数组（关联 visitor_tag.tag_code）',
  `visit_count` INT NOT NULL DEFAULT 0 COMMENT '到访次数',
  `avg_stay_days` DECIMAL(4,1) NOT NULL DEFAULT 0.0 COMMENT '平均停留天数',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '订单数',
  `total_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '累计消费金额',
  `avg_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '人均消费金额',
  `rural_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '助农消费金额',
  `last_active_at` DATETIME DEFAULT NULL COMMENT '最近活跃时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_period` (`user_id`, `stat_period`),
  KEY `idx_persona` (`persona_type`),
  KEY `idx_source` (`source_province`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='游客画像聚合（按周期滚动更新）';

DROP TABLE IF EXISTS `visitor_tag`;
CREATE TABLE `visitor_tag` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tag_code` VARCHAR(32) NOT NULL COMMENT '标签编码，如 KARST_VIEW',
  `tag_name` VARCHAR(32) NOT NULL COMMENT '标签名称，如 喀斯特山水',
  `tag_group` TINYINT NOT NULL DEFAULT 2 COMMENT '标签分组 1人群 2偏好 3消费 4地形',
  `tag_weight` INT NOT NULL DEFAULT 0 COMMENT '标签热度权重（用于标签云字号）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tag_code` (`tag_code`),
  KEY `idx_group` (`tag_group`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='游客画像标签字典';


DROP TABLE IF EXISTS `visitor_feedback`;
CREATE TABLE `visitor_feedback` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '提交用户ID',
  `contact` VARCHAR(64) DEFAULT NULL COMMENT '联系方式',
  `fb_type` TINYINT NOT NULL DEFAULT 1 COMMENT '反馈类型 1投诉 2建议 3故障 4咨询',
  `content` VARCHAR(1000) NOT NULL COMMENT '反馈内容',
  `images` VARCHAR(1000) DEFAULT NULL COMMENT '图片素材ID（JSON 数组）',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景区ID',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态 0待处理 1处理中 2已回复 3已关闭',
  `reply` VARCHAR(1000) DEFAULT NULL COMMENT '回复内容',
  `handler_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '处理人ID',
  `handled_at` DATETIME DEFAULT NULL COMMENT '处理时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  PRIMARY KEY (`id`),
  KEY `idx_status` (`status`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='小程序用户反馈与投诉';

DROP TABLE IF EXISTS `user_favorite`;
CREATE TABLE `user_favorite` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `biz_type` TINYINT NOT NULL DEFAULT 1 COMMENT '收藏类型 1景区 2商品 3路线',
  `biz_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '业务ID（景区/商品ID，路线类型可为空）',
  `biz_no` VARCHAR(64) DEFAULT NULL COMMENT '业务编号（路线编号）',
  `biz_name` VARCHAR(128) DEFAULT NULL COMMENT '收藏名称快照',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_biz` (`user_id`, `biz_type`, `biz_no`, `biz_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='小程序用户收藏（景区/商品/路线）';


-- ============================================================
-- @domain 五、路线与算法域 | 个性化路线、行程节点、遗传算法任务与离线资源
-- ============================================================

DROP TABLE IF EXISTS `user_route`;
CREATE TABLE `user_route` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `route_no` VARCHAR(32) NOT NULL COMMENT '路线编号，如 RT20260913008',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属用户ID',
  `route_name` VARCHAR(64) NOT NULL COMMENT '路线名称，如 方案A·经典精华高效优选解',
  `persona_type` TINYINT NOT NULL DEFAULT 1 COMMENT '人群标签 1普通游客 2摄影爱好者 3亲子家庭 4老年游客 5徒步爱好者',
  `persona_tags` JSON DEFAULT NULL COMMENT '多标签权重融合（最多 2 个标签）',
  `travel_date` DATE DEFAULT NULL COMMENT '出行日期',
  `day_count` DECIMAL(3,1) NOT NULL DEFAULT 1.0 COMMENT '行程天数 0.5 / 1 / 2',
  `budget_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '人均预算（元）',
  `power_level` TINYINT NOT NULL DEFAULT 1 COMMENT '体力情况 1轻松 2适中 3较强',
  `prefer_attraction_ids` JSON DEFAULT NULL COMMENT '偏好景点ID数组',
  `strategy_type` TINYINT NOT NULL DEFAULT 1 COMMENT '求解策略 1高效优选 2慢游人文 3错峰小众',
  `total_hours` DECIMAL(4,1) NOT NULL DEFAULT 0.0 COMMENT '总时长（小时）',
  `total_cost` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '人均费用（元）',
  `total_walk_km` DECIMAL(5,1) NOT NULL DEFAULT 0.0 COMMENT '步行距离（公里）',
  `total_climb_m` INT NOT NULL DEFAULT 0 COMMENT '累计爬升（米）',
  `crowd_level` TINYINT NOT NULL DEFAULT 2 COMMENT '人流等级 1较低 2适中 3偏高 4拥挤',
  `match_score` DECIMAL(4,1) NOT NULL DEFAULT 0.0 COMMENT '匹配度 %',
  `algo_task_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '对应算法任务ID',
  `plan_status` TINYINT NOT NULL DEFAULT 2 COMMENT '状态 1生成中 2已生成 3已保存 4已出行 5已过期',
  `is_saved` TINYINT NOT NULL DEFAULT 0 COMMENT '是否收藏 0否 1是',
  `is_shared` TINYINT NOT NULL DEFAULT 0 COMMENT '是否分享 0否 1是',
  `share_code` VARCHAR(32) DEFAULT NULL COMMENT '分享码',
  `source` TINYINT NOT NULL DEFAULT 1 COMMENT '来源 1用户生成 2官方推荐线路',
  `is_recommended` TINYINT NOT NULL DEFAULT 0 COMMENT '是否推荐到小程序首页 0否 1是',
  `chain_record_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '路线版权存证记录ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_route_no` (`route_no`),
  KEY `idx_user_status` (`user_id`, `plan_status`),
  KEY `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户个性化路线方案（遗传算法输出结果）';

DROP TABLE IF EXISTS `route_item`;
CREATE TABLE `route_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `route_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '路线ID',
  `seq_no` INT NOT NULL DEFAULT 0 COMMENT '行程顺序号，从 1 开始',
  `item_type` TINYINT NOT NULL DEFAULT 1 COMMENT '节点类型 1景点 2餐饮 3住宿 4交通 5乡村体验 6购物',
  `attraction_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景点ID',
  `rural_resource_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联乡村资源ID',
  `product_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联商品/服务ID',
  `item_name` VARCHAR(64) NOT NULL COMMENT '节点名称快照',
  `start_time` TIME DEFAULT NULL COMMENT '建议开始时间',
  `end_time` TIME DEFAULT NULL COMMENT '建议结束时间',
  `stay_minutes` INT NOT NULL DEFAULT 0 COMMENT '停留时长（分钟）',
  `cost_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '该节点费用（元）',
  `walk_distance` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '步行距离（公里）',
  `climb_height` INT NOT NULL DEFAULT 0 COMMENT '爬升（米）',
  `transport_mode` TINYINT NOT NULL DEFAULT 1 COMMENT '交通方式 1步行 2接驳车 3竹筏游船 4骑行 5自驾',
  `crowd_level` TINYINT NOT NULL DEFAULT 2 COMMENT '该节点人流等级 1较低 2适中 3偏高 4拥挤',
  `tip_text` VARCHAR(255) DEFAULT NULL COMMENT '提示文案，如 台阶较陡，可绕行缓坡',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_route_seq` (`route_id`, `seq_no`),
  KEY `idx_attraction` (`attraction_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='路线行程节点（时间轴数据源）';

DROP TABLE IF EXISTS `algo_task`;
CREATE TABLE `algo_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '发起用户ID',
  `route_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联路线ID',
  `task_type` TINYINT NOT NULL DEFAULT 1 COMMENT '任务类型 1路线规划 2行程重算 3客流预测',
  `input_params` JSON DEFAULT NULL COMMENT '输入参数：时间/预算/体力/人群标签/偏好',
  `constraints` JSON DEFAULT NULL COMMENT '约束条件：地形上限、人流权重、必去景点',
  `population_size` INT NOT NULL DEFAULT 120 COMMENT '种群规模',
  `max_generation` INT NOT NULL DEFAULT 80 COMMENT '最大迭代代数',
  `actual_generation` INT DEFAULT NULL COMMENT '实际迭代代数',
  `best_fitness` DECIMAL(6,4) DEFAULT NULL COMMENT '最优适应度',
  `result_count` INT NOT NULL DEFAULT 3 COMMENT '返回方案数量',
  `cost_ms` INT DEFAULT NULL COMMENT '求解耗时（毫秒）',
  `engine` TINYINT NOT NULL DEFAULT 1 COMMENT '计算引擎 1云函数弹性计算 2本地服务实例',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0排队中 1求解中 2成功 3失败',
  `error_msg` VARCHAR(255) DEFAULT NULL COMMENT '失败原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `finished_at` DATETIME DEFAULT NULL COMMENT '完成时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_user_time` (`user_id`, `created_at`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='遗传算法求解任务（云函数弹性计算记录）';

DROP TABLE IF EXISTS `offline_package`;
CREATE TABLE `offline_package` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '用户ID',
  `package_type` TINYINT NOT NULL DEFAULT 0 COMMENT '离线包类型 1离线地图 2路线数据 3订单凭证 4农户联系方式',
  `biz_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业务ID（路线ID / 订单ID）',
  `area_code` VARCHAR(32) DEFAULT NULL COMMENT '地图区域编码',
  `file_url` VARCHAR(500) DEFAULT NULL COMMENT '离线包地址',
  `file_size` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
  `cache_status` TINYINT NOT NULL DEFAULT 0 COMMENT '缓存状态 0待下载 1已缓存 2已过期',
  `downloaded_at` DATETIME DEFAULT NULL COMMENT '缓存时间',
  `expire_at` DATETIME DEFAULT NULL COMMENT '过期时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_id_package_type` (`user_id`, `package_type`),
  KEY `idx_expire_at` (`expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='小程序离线资源缓存记录（山区弱网适配）';


-- ============================================================
-- @domain 六、商户农户与商品域 | 入驻审核、经营主体、店铺与商品服务
-- ============================================================

DROP TABLE IF EXISTS `merchant_apply`;
CREATE TABLE `merchant_apply` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no` VARCHAR(32) NOT NULL COMMENT '申请单号',
  `apply_type` TINYINT NOT NULL DEFAULT 1 COMMENT '申请类型 1商户 2农户',
  `subject_name` VARCHAR(64) NOT NULL COMMENT '申请主体名称',
  `contact_name` VARCHAR(32) NOT NULL COMMENT '联系人',
  `contact_phone` VARCHAR(20) NOT NULL COMMENT '联系电话',
  `id_card_hash` VARCHAR(64) DEFAULT NULL COMMENT '身份证号哈希',
  `business_license_no` VARCHAR(64) DEFAULT NULL COMMENT '营业执照号 / 合作社登记证号',
  `license_file_ids` JSON DEFAULT NULL COMMENT '资质文件素材ID数组',
  `id_card_file_ids` JSON DEFAULT NULL COMMENT '身份证明文件素材ID数组',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属景区ID',
  `county` VARCHAR(32) DEFAULT NULL COMMENT '所属县区',
  `town` VARCHAR(32) DEFAULT NULL COMMENT '所属乡镇',
  `village` VARCHAR(32) DEFAULT NULL COMMENT '所属村',
  `main_category` VARCHAR(64) DEFAULT NULL COMMENT '主营类目，如 农特产品 / 民宿',
  `apply_desc` VARCHAR(500) DEFAULT NULL COMMENT '申请说明',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '审核状态 0待审核 1已通过 2已驳回 3材料补充中',
  `reject_reason` VARCHAR(255) DEFAULT NULL COMMENT '驳回原因',
  `auditor_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人ID',
  `audit_time` DATETIME DEFAULT NULL COMMENT '审核时间',
  `chain_record_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '资质存证记录ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apply_no` (`apply_no`),
  KEY `idx_status_time` (`status`, `created_at`),
  KEY `idx_apply_type` (`apply_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商户 / 农户入驻申请与审核';

DROP TABLE IF EXISTS `merchant`;
CREATE TABLE `merchant` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `merchant_code` VARCHAR(32) NOT NULL COMMENT '商户编码',
  `merchant_name` VARCHAR(64) NOT NULL COMMENT '商户名称',
  `merchant_type` TINYINT NOT NULL DEFAULT 1 COMMENT '商户类型 1民宿 2餐饮 3景区运营方 4其他',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '对应登录账号ID',
  `apply_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '来源入驻申请ID',
  `contact_name` VARCHAR(32) DEFAULT NULL COMMENT '联系人',
  `contact_phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属景区ID',
  `address` VARCHAR(255) DEFAULT NULL COMMENT '经营地址',
  `longitude` DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  `latitude` DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  `license_no` VARCHAR(64) DEFAULT NULL COMMENT '营业执照号',
  `license_expire_date` DATE DEFAULT NULL COMMENT '证照有效期',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 6.00 COMMENT '佣金费率 %（民宿餐饮 5-8）',
  `settle_account` VARCHAR(64) DEFAULT NULL COMMENT '结算账户（加密存储）',
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0 COMMENT '综合评分',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '累计订单数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1正常经营',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_code` (`merchant_code`),
  KEY `idx_spot` (`spot_id`),
  KEY `idx_merchant_type_status` (`merchant_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='入驻商户';

DROP TABLE IF EXISTS `farmer`;
CREATE TABLE `farmer` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `farmer_code` VARCHAR(32) NOT NULL COMMENT '农户编码',
  `farmer_name` VARCHAR(64) NOT NULL COMMENT '农户 / 合作社名称',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '对应登录账号ID',
  `apply_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '来源入驻申请ID',
  `id_card_hash` VARCHAR(64) DEFAULT NULL COMMENT '身份证号哈希（存证用）',
  `phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
  `county` VARCHAR(32) DEFAULT NULL COMMENT '所属县区',
  `town` VARCHAR(32) DEFAULT NULL COMMENT '所属乡镇',
  `village` VARCHAR(32) DEFAULT NULL COMMENT '所属村',
  `farmer_type` TINYINT NOT NULL DEFAULT 1 COMMENT '农户类型 1种植 2养殖 3手作 4合作社',
  `main_products` JSON DEFAULT NULL COMMENT '主营农产品数组',
  `land_area` DECIMAL(10,2) DEFAULT NULL COMMENT '种植 / 经营面积（亩）',
  `rural_resource_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联乡村旅游资源ID',
  `cooperative_name` VARCHAR(64) DEFAULT NULL COMMENT '所属合作社名称',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 10.00 COMMENT '助农分成费率 %',
  `settle_account` VARCHAR(64) DEFAULT NULL COMMENT '结算账户（加密存储）',
  `verify_status` TINYINT NOT NULL DEFAULT 0 COMMENT '资质核验状态 0待核验 1已核验 2核验不通过',
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0 COMMENT '综合评分',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '累计订单数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1正常经营',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_farmer_code` (`farmer_code`),
  KEY `idx_county` (`county`),
  KEY `idx_resource` (`rural_resource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='入驻农户 / 合作社';

DROP TABLE IF EXISTS `shop`;
CREATE TABLE `shop` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `shop_code` VARCHAR(32) NOT NULL COMMENT '店铺编码',
  `shop_name` VARCHAR(64) NOT NULL COMMENT '店铺名称',
  `owner_type` TINYINT NOT NULL DEFAULT 1 COMMENT '经营主体类型 1商户 2农户',
  `merchant_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '商户ID（owner_type=1）',
  `farmer_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '农户ID（owner_type=2）',
  `shop_type` TINYINT NOT NULL DEFAULT 1 COMMENT '店铺类型 1农特产品 2民宿 3餐饮 4体验项目 5游玩项目',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属景区ID',
  `rural_resource_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联乡村资源ID',
  `logo_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '店铺 Logo 素材ID',
  `intro` VARCHAR(500) DEFAULT NULL COMMENT '店铺简介',
  `contact_phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
  `service_area` VARCHAR(128) DEFAULT NULL COMMENT '服务区域说明',
  `deliver_type` TINYINT NOT NULL DEFAULT 1 COMMENT '履约方式 1快递发货 2到店自提 3现场服务',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 10.00 COMMENT '分成费率 %',
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0 COMMENT '店铺评分',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '累计订单数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0待上架 1营业中 2已下架',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop_code` (`shop_code`),
  KEY `idx_owner` (`owner_type`, `merchant_id`, `farmer_id`),
  KEY `idx_spot` (`spot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='店铺（商户与农户统一店铺模型）';

DROP TABLE IF EXISTS `product`;
CREATE TABLE `product` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` VARCHAR(32) NOT NULL COMMENT '商品编码',
  `shop_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属店铺ID',
  `product_name` VARCHAR(128) NOT NULL COMMENT '商品 / 服务名称',
  `product_type` TINYINT NOT NULL DEFAULT 1 COMMENT '类型 1农特产品 2民宿房型 3餐饮套餐 4乡村体验 5景区门票 6游玩项目',
  `category_code` VARCHAR(32) DEFAULT NULL COMMENT '类目编码',
  `cover_media_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '封面素材ID',
  `images` JSON DEFAULT NULL COMMENT '图集素材ID数组',
  `detail` MEDIUMTEXT DEFAULT NULL COMMENT '商品详情（富文本）',
  `price` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '售价（元）',
  `market_price` DECIMAL(10,2) DEFAULT NULL COMMENT '划线价（元）',
  `unit` VARCHAR(16) DEFAULT NULL COMMENT '计价单位，如 500g / 间夜 / 人',
  `stock` INT NOT NULL DEFAULT 0 COMMENT '库存',
  `sold_count` INT NOT NULL DEFAULT 0 COMMENT '累计销量',
  `is_farmer_direct` TINYINT NOT NULL DEFAULT 0 COMMENT '是否农户直供 0否 1是',
  `origin_place` VARCHAR(64) DEFAULT NULL COMMENT '产地，如 龙胜各族自治县龙脊镇',
  `shelf_life` VARCHAR(32) DEFAULT NULL COMMENT '保质期说明',
  `delivery_note` VARCHAR(255) DEFAULT NULL COMMENT '发货 / 履约说明',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态 0待审核 1已通过 2已驳回',
  `audit_remark` VARCHAR(255) DEFAULT NULL COMMENT '审核意见',
  `auditor_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人ID',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '上下架 0下架 1上架',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_code` (`product_code`),
  KEY `idx_shop_status` (`shop_id`, `status`),
  KEY `idx_type_audit` (`product_type`, `audit_status`),
  KEY `idx_direct` (`is_farmer_direct`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品 / 服务（农产、民宿、餐饮、体验、门票统一模型）';

DROP TABLE IF EXISTS `product_sku`;
CREATE TABLE `product_sku` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '商品ID',
  `sku_code` VARCHAR(32) NOT NULL COMMENT '规格编码',
  `spec_name` VARCHAR(64) NOT NULL COMMENT '规格名称，如 500g / 5 斤装 / 大床房',
  `price` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '规格售价（元）',
  `stock` INT NOT NULL DEFAULT 0 COMMENT '规格库存',
  `sold_count` INT NOT NULL DEFAULT 0 COMMENT '规格销量',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sku_code` (`sku_code`),
  KEY `idx_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品规格 SKU';


-- ============================================================
-- @domain 七、交易与结算域 | 订单、支付退款、分成规则与农户结算
-- ============================================================

DROP TABLE IF EXISTS `biz_order`;
CREATE TABLE `biz_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号，如 GL202609130028',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '下单游客ID',
  `order_type` TINYINT NOT NULL DEFAULT 1 COMMENT '订单类型 1景区门票 2民宿住宿 3餐饮 4乡村体验 5农特产品 6游玩项目',
  `spot_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联景区ID',
  `total_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '订单总额（元）',
  `discount_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '优惠金额（元）',
  `pay_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '实付金额（元）',
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '平台佣金合计（元）',
  `owner_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '商户 / 农户实收金额（元）',
  `has_farmer_item` TINYINT NOT NULL DEFAULT 0 COMMENT '是否含助农商品 0否 1是',
  `pay_status` TINYINT NOT NULL DEFAULT 0 COMMENT '支付状态 0待支付 1已支付 2已退款 3部分退款',
  `order_status` TINYINT NOT NULL DEFAULT 0 COMMENT '订单状态 0待付款 1待接单 2待出行 3服务中 4已完成 5已取消 6已退款',
  `refund_status` TINYINT NOT NULL DEFAULT 0 COMMENT '退款状态 0无退款 1退款中 2已退款 3已驳回',
  `channel` TINYINT NOT NULL DEFAULT 1 COMMENT '下单渠道 1微信小程序 2管理后台代下单',
  `contact_name` VARCHAR(32) DEFAULT NULL COMMENT '联系人',
  `contact_phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
  `travel_date` DATE DEFAULT NULL COMMENT '出行 / 使用日期',
  `visitor_count` INT NOT NULL DEFAULT 1 COMMENT '出行人数',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '订单备注',
  `cancel_reason` VARCHAR(255) DEFAULT NULL COMMENT '取消原因',
  `chain_record_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '交易存证记录ID',
  `paid_at` DATETIME DEFAULT NULL COMMENT '支付时间',
  `finished_at` DATETIME DEFAULT NULL COMMENT '完成时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_user_status` (`user_id`, `order_status`),
  KEY `idx_spot_created` (`spot_id`, `created_at`),
  KEY `idx_pay_status` (`pay_status`),
  KEY `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='订单主表（门票、民宿、餐饮、体验、农产统一订单模型）';

DROP TABLE IF EXISTS `order_item`;
CREATE TABLE `order_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单ID',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号（冗余，便于履约查询）',
  `product_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '商品ID',
  `sku_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '规格ID',
  `shop_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '店铺ID',
  `owner_type` TINYINT NOT NULL DEFAULT 1 COMMENT '经营主体类型 1商户 2农户',
  `owner_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '商户ID或农户ID（履约方）',
  `owner_name` VARCHAR(64) DEFAULT NULL COMMENT '履约方名称快照',
  `product_name` VARCHAR(128) NOT NULL COMMENT '商品名称快照',
  `spec_name` VARCHAR(64) DEFAULT NULL COMMENT '规格名称快照',
  `unit_price` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '成交单价（元）',
  `quantity` INT NOT NULL DEFAULT 1 COMMENT '数量',
  `amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '小计金额（元）',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '分成费率 %',
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '平台佣金额（元）',
  `owner_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '履约方实收（元）',
  `use_date` DATE DEFAULT NULL COMMENT '使用日期',
  `use_status` TINYINT NOT NULL DEFAULT 1 COMMENT '使用状态 1待使用 2已使用 3已退款 4已过期',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_order` (`order_id`),
  KEY `idx_product` (`product_id`),
  KEY `idx_owner` (`owner_type`, `owner_id`),
  KEY `idx_use_date` (`use_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='订单明细（按履约方拆分，支撑分成结算）';

DROP TABLE IF EXISTS `payment_record`;
CREATE TABLE `payment_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pay_no` VARCHAR(32) NOT NULL COMMENT '支付流水号',
  `order_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单ID',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '支付用户ID',
  `pay_channel` TINYINT NOT NULL DEFAULT 1 COMMENT '支付渠道 1微信支付 2余额 3线下收款',
  `transaction_id` VARCHAR(64) DEFAULT NULL COMMENT '第三方交易号',
  `amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '支付金额（元）',
  `pay_status` TINYINT NOT NULL DEFAULT 0 COMMENT '支付状态 0待支付 1成功 2失败 3已退款',
  `pay_time` DATETIME DEFAULT NULL COMMENT '支付时间',
  `notify_time` DATETIME DEFAULT NULL COMMENT '回调时间',
  `raw_response` JSON DEFAULT NULL COMMENT '第三方回调原始报文',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_no` (`pay_no`),
  KEY `idx_order` (`order_id`),
  KEY `idx_transaction` (`transaction_id`),
  KEY `idx_pay_time` (`pay_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='支付记录';

DROP TABLE IF EXISTS `refund_record`;
CREATE TABLE `refund_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `refund_no` VARCHAR(32) NOT NULL COMMENT '退款单号',
  `order_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单ID',
  `payment_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '支付记录ID',
  `refund_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '退款金额（元）',
  `refund_type` TINYINT NOT NULL DEFAULT 1 COMMENT '退款类型 1全额 2部分',
  `refund_reason` VARCHAR(255) DEFAULT NULL COMMENT '退款原因',
  `apply_user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '申请人ID',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态 0待审核 1已同意 2已驳回',
  `auditor_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人ID',
  `refund_status` TINYINT NOT NULL DEFAULT 0 COMMENT '退款状态 0待处理 1处理中 2已退款 3已驳回',
  `third_refund_no` VARCHAR(64) DEFAULT NULL COMMENT '第三方退款单号',
  `refund_time` DATETIME DEFAULT NULL COMMENT '退款到账时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_no` (`refund_no`),
  KEY `idx_order` (`order_id`),
  KEY `idx_status` (`refund_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='退款记录';

DROP TABLE IF EXISTS `commission_rule`;
CREATE TABLE `commission_rule` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code` VARCHAR(32) NOT NULL COMMENT '规则编码',
  `rule_name` VARCHAR(64) NOT NULL COMMENT '规则名称',
  `biz_type` TINYINT NOT NULL DEFAULT 1 COMMENT '业务类型 1民宿餐饮 2农产品 3门票 4乡村体验 5游玩项目',
  `owner_type` TINYINT NOT NULL DEFAULT 1 COMMENT '适用主体 1商户 2农户',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '平台分成费率 %',
  `settle_period` TINYINT NOT NULL DEFAULT 2 COMMENT '结算周期 1T+1 2T+7 3月结',
  `effective_from` DATE NOT NULL COMMENT '生效日期',
  `effective_to` DATE DEFAULT NULL COMMENT '失效日期（空为长期有效）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态 0停用 1启用',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rule_code` (`rule_code`),
  KEY `idx_biz_owner` (`biz_type`, `owner_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='分成与佣金规则（民宿餐饮 5-8%，助农 10%）';

DROP TABLE IF EXISTS `settlement_batch`;
CREATE TABLE `settlement_batch` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_no` VARCHAR(32) NOT NULL COMMENT '结算批次号',
  `owner_type` TINYINT NOT NULL DEFAULT 1 COMMENT '结算主体类型 1商户 2农户 3平台',
  `owner_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '商户ID或农户ID',
  `owner_name` VARCHAR(64) DEFAULT NULL COMMENT '结算主体名称快照',
  `period_start` DATE NOT NULL COMMENT '结算周期开始日期',
  `period_end` DATE NOT NULL COMMENT '结算周期结束日期',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '涉及订单数',
  `total_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '交易总额（元）',
  `commission_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '平台佣金（元）',
  `settle_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '实际结算金额（元）',
  `settle_status` TINYINT NOT NULL DEFAULT 0 COMMENT '结算状态 0待结算 1结算中 2已结算 3已驳回',
  `settle_time` DATETIME DEFAULT NULL COMMENT '结算完成时间',
  `operator_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '操作人ID',
  `chain_record_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '结算存证记录ID',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_batch_no` (`batch_no`),
  KEY `idx_owner` (`owner_type`, `owner_id`),
  KEY `idx_status` (`settle_status`),
  KEY `idx_period` (`period_start`, `period_end`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='结算批次（商户农户分成结算）';

DROP TABLE IF EXISTS `settlement_detail`;
CREATE TABLE `settlement_detail` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '结算批次ID',
  `order_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单ID',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号',
  `order_item_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '订单明细ID',
  `biz_type` TINYINT NOT NULL DEFAULT 1 COMMENT '业务类型 1民宿餐饮 2农产品 3门票 4乡村体验 5游玩项目',
  `order_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '订单金额（元）',
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00 COMMENT '分成费率 %',
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '平台佣金（元）',
  `settle_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '结算金额（元）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_batch` (`batch_id`),
  KEY `idx_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='结算批次明细';


-- ============================================================
-- @domain 八、安全与存证域 | 区块链存证与操作审计留痕
-- ============================================================

DROP TABLE IF EXISTS `blockchain_record`;
CREATE TABLE `blockchain_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `record_no` VARCHAR(32) NOT NULL COMMENT '存证编号',
  `biz_type` TINYINT NOT NULL DEFAULT 1 COMMENT '存证业务类型 1订单交易 2游客身份 3农户资质 4结算批次 5路线版权 6操作审计',
  `biz_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '业务数据ID',
  `biz_no` VARCHAR(64) DEFAULT NULL COMMENT '业务单号',
  `data_summary` VARCHAR(255) DEFAULT NULL COMMENT '存证内容摘要（脱敏）',
  `data_hash` VARCHAR(128) NOT NULL COMMENT '业务数据哈希（上链内容，不含明文）',
  `prev_hash` VARCHAR(128) DEFAULT NULL COMMENT '前一条存证哈希（链式校验）',
  `block_height` BIGINT UNSIGNED DEFAULT NULL COMMENT '区块高度',
  `tx_hash` VARCHAR(128) DEFAULT NULL COMMENT '链上交易哈希',
  `chain_status` TINYINT NOT NULL DEFAULT 0 COMMENT '上链状态 0待上链 1已上链 2失败',
  `confirm_time` DATETIME DEFAULT NULL COMMENT '链上确认时间',
  `cost_ms` INT DEFAULT NULL COMMENT '上链耗时（毫秒）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_record_no` (`record_no`),
  UNIQUE KEY `uk_data_hash` (`data_hash`),
  KEY `idx_biz` (`biz_type`, `biz_id`),
  KEY `idx_block_height` (`block_height`),
  KEY `idx_chain_status` (`chain_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='区块链存证记录（仅存哈希摘要，保护游客隐私）';

DROP TABLE IF EXISTS `audit_log`;
CREATE TABLE `audit_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '操作人ID',
  `user_name` VARCHAR(64) DEFAULT NULL COMMENT '操作人名称',
  `user_type` TINYINT DEFAULT NULL COMMENT '操作人类型 1游客 2平台管理员 3景区管理员 4商户 5农户',
  `module` VARCHAR(32) DEFAULT NULL COMMENT '所属模块 dashboard/flow/profile/merchant/content/security',
  `action` TINYINT NOT NULL DEFAULT 1 COMMENT '操作类型 1新增 2修改 3删除 4审核 5导出 6登录 7下发指令',
  `biz_type` VARCHAR(32) DEFAULT NULL COMMENT '业务类型',
  `biz_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '业务数据ID',
  `before_data` JSON DEFAULT NULL COMMENT '变更前数据快照',
  `after_data` JSON DEFAULT NULL COMMENT '变更后数据快照',
  `operation_ip` VARCHAR(45) DEFAULT NULL COMMENT '操作IP',
  `user_agent` VARCHAR(255) DEFAULT NULL COMMENT '客户端 UA',
  `result` TINYINT NOT NULL DEFAULT 1 COMMENT '操作结果 0失败 1成功',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注 / 失败原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `created_at`),
  KEY `idx_module_time` (`module`, `created_at`),
  KEY `idx_biz` (`biz_type`, `biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='后台操作审计日志（分级权限留痕）';

-- ============================================================
-- 业务智能体域（管理端智能体 + 小程序游客智能体）
-- ============================================================
DROP TABLE IF EXISTS `agent_session`;
CREATE TABLE `agent_session` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `session_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT DEFAULT NULL,
  `agent_role` VARCHAR(16) DEFAULT 'VISITOR',
  `channel` VARCHAR(16) DEFAULT 'ADMIN',
  `title` VARCHAR(128) DEFAULT NULL,
  `slots_json` TEXT,
  `pending_action` TEXT,
  `message_count` INT DEFAULT 0,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX agent_session_uk_no ON agent_session (session_no);
CREATE INDEX agent_session_idx_user ON agent_session (user_id);

DROP TABLE IF EXISTS `agent_message`;
CREATE TABLE `agent_message` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `session_id` BIGINT NOT NULL,
  `role` VARCHAR(16) NOT NULL,
  `content` VARCHAR(2000) DEFAULT NULL,
  `intent` VARCHAR(32) DEFAULT NULL,
  `tool_code` VARCHAR(32) DEFAULT NULL,
  `data_json` TEXT,
  `provider` VARCHAR(32) DEFAULT NULL,
  `grounded` TINYINT DEFAULT 1,
  `latency_ms` INT DEFAULT 0,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX agent_message_idx_session ON agent_message (session_id);

DROP TABLE IF EXISTS `agent_audit_log`;
CREATE TABLE `agent_audit_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `session_no` VARCHAR(32) DEFAULT NULL,
  `user_id` BIGINT DEFAULT NULL,
  `user_name` VARCHAR(64) DEFAULT NULL,
  `agent_role` VARCHAR(16) DEFAULT NULL,
  `channel` VARCHAR(16) DEFAULT NULL,
  `question` VARCHAR(500) DEFAULT NULL,
  `intent` VARCHAR(32) DEFAULT NULL,
  `tool_code` VARCHAR(32) DEFAULT NULL,
  `query_text` VARCHAR(1000) DEFAULT NULL,
  `allowed` TINYINT NOT NULL DEFAULT 1,
  `block_reason` VARCHAR(500) DEFAULT NULL,
  `row_count` INT DEFAULT 0,
  `cost_ms` INT DEFAULT 0,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX agent_audit_idx_allowed ON agent_audit_log (allowed);
CREATE INDEX agent_audit_idx_session ON agent_audit_log (session_no);