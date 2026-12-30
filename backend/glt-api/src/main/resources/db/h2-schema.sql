-- 本地免安装联调脚本：由 database/schema.sql 自动转换生成（H2 2.x / MySQL 兼容模式）
-- 仅包含两条核心链路涉及的表，便于不装 MySQL 也能把接口跑起来。

DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL,
  `nickname` VARCHAR(64) DEFAULT NULL,
  `real_name` VARCHAR(32) DEFAULT NULL,
  `phone` VARCHAR(20) DEFAULT NULL,
  `id_card_hash` VARCHAR(64) DEFAULT NULL,
  `avatar_url` VARCHAR(255) DEFAULT NULL,
  `password` VARCHAR(100) NOT NULL DEFAULT '',
  `user_type` TINYINT NOT NULL DEFAULT 1,
  `open_id` VARCHAR(64) DEFAULT NULL,
  `union_id` VARCHAR(64) DEFAULT NULL,
  `gender` TINYINT DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `register_source` TINYINT DEFAULT NULL,
  `last_login_at` DATETIME DEFAULT NULL,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_user_uk_username ON sys_user (username);
CREATE INDEX sys_user_idx_phone ON sys_user (phone);
CREATE INDEX sys_user_idx_type_status ON sys_user (user_type, status);

DROP TABLE IF EXISTS `sys_role`;
CREATE TABLE `sys_role` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `role_code` VARCHAR(32) NOT NULL,
  `role_name` VARCHAR(32) NOT NULL,
  `role_level` TINYINT NOT NULL DEFAULT 0,
  `description` VARCHAR(255) DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_role_uk_role_code ON sys_role (role_code);

DROP TABLE IF EXISTS `sys_user_role`;
CREATE TABLE `sys_user_role` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `role_id` BIGINT  NOT NULL DEFAULT 0,
  `data_scope` TINYINT NOT NULL DEFAULT 0,
  `scope_spot_id` BIGINT  DEFAULT NULL,
  `scope_owner_id` BIGINT  DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_user_role_uk_user_id_role_id ON sys_user_role (user_id, role_id);
CREATE INDEX sys_user_role_idx_role_id ON sys_user_role (role_id);

DROP TABLE IF EXISTS `sys_permission`;
CREATE TABLE `sys_permission` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `perm_code` VARCHAR(64) NOT NULL,
  `perm_name` VARCHAR(64) NOT NULL,
  `module` VARCHAR(32) NOT NULL,
  `perm_type` TINYINT NOT NULL DEFAULT 0,
  `parent_id` BIGINT  NOT NULL DEFAULT 0,
  `sort_no` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_permission_uk_perm_code ON sys_permission (perm_code);
CREATE INDEX sys_permission_idx_module ON sys_permission (module);

DROP TABLE IF EXISTS `sys_role_permission`;
CREATE TABLE `sys_role_permission` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `role_id` BIGINT  NOT NULL DEFAULT 0,
  `permission_id` BIGINT  NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_role_permission_uk_role_id_permission_id ON sys_role_permission (role_id, permission_id);
CREATE INDEX sys_role_permission_idx_permission_id ON sys_role_permission (permission_id);

DROP TABLE IF EXISTS `sys_login_log`;
CREATE TABLE `sys_login_log` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  DEFAULT NULL,
  `login_name` VARCHAR(64) DEFAULT NULL,
  `login_type` TINYINT NOT NULL DEFAULT 0,
  `login_ip` VARCHAR(45) DEFAULT NULL,
  `user_agent` VARCHAR(255) DEFAULT NULL,
  `login_result` TINYINT NOT NULL DEFAULT 0,
  `fail_reason` VARCHAR(128) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX sys_login_log_idx_user_id_created_at ON sys_login_log (user_id, created_at);
CREATE INDEX sys_login_log_idx_created_at ON sys_login_log (created_at);

DROP TABLE IF EXISTS `scenic_spot`;
CREATE TABLE `scenic_spot` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `spot_code` VARCHAR(32) NOT NULL,
  `spot_name` VARCHAR(64) NOT NULL,
  `region_code` VARCHAR(12) DEFAULT NULL,
  `region_name` VARCHAR(64) DEFAULT NULL,
  `address` VARCHAR(255) DEFAULT NULL,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `spot_level` VARCHAR(16) DEFAULT NULL,
  `max_capacity` INT NOT NULL DEFAULT 0,
  `warn_capacity` INT NOT NULL DEFAULT 0,
  `open_time` TIME DEFAULT NULL,
  `close_time` TIME DEFAULT NULL,
  `ticket_phone` VARCHAR(32) DEFAULT NULL,
  `cover_media_id` BIGINT  DEFAULT NULL,
  `intro` VARCHAR(2000) DEFAULT NULL,
  `terrain_desc` VARCHAR(255) DEFAULT NULL,
  `is_pilot` TINYINT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX scenic_spot_uk_spot_code ON scenic_spot (spot_code);
CREATE INDEX scenic_spot_idx_region ON scenic_spot (region_code);
CREATE INDEX scenic_spot_idx_status ON scenic_spot (status);

DROP TABLE IF EXISTS `spot_zone`;
CREATE TABLE `spot_zone` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `spot_id` BIGINT  NOT NULL DEFAULT 0,
  `zone_code` VARCHAR(32) NOT NULL,
  `zone_name` VARCHAR(64) NOT NULL,
  `zone_type` TINYINT NOT NULL DEFAULT 2,
  `capacity` INT NOT NULL DEFAULT 0,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `heat_row` TINYINT DEFAULT NULL,
  `heat_col` TINYINT DEFAULT NULL,
  `sort_no` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX spot_zone_uk_spot_zone ON spot_zone (spot_id, zone_code);
CREATE INDEX spot_zone_idx_spot ON spot_zone (spot_id);

DROP TABLE IF EXISTS `attraction`;
CREATE TABLE `attraction` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `attr_code` VARCHAR(32) NOT NULL,
  `attr_name` VARCHAR(64) NOT NULL,
  `spot_id` BIGINT  DEFAULT NULL,
  `zone_id` BIGINT  DEFAULT NULL,
  `attr_type` TINYINT NOT NULL DEFAULT 1,
  `region_name` VARCHAR(64) DEFAULT NULL,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `ticket_price` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `suggest_minutes` INT NOT NULL DEFAULT 60,
  `open_time` TIME DEFAULT NULL,
  `close_time` TIME DEFAULT NULL,
  `best_time_desc` VARCHAR(128) DEFAULT NULL,
  `cover_media_id` BIGINT  DEFAULT NULL,
  `intro` VARCHAR(2000) DEFAULT NULL,
  `tags` VARCHAR(1000) DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX attraction_uk_attr_code ON attraction (attr_code);
CREATE INDEX attraction_idx_spot_zone ON attraction (spot_id, zone_id);
CREATE INDEX attraction_idx_type ON attraction (attr_type);
CREATE INDEX attraction_idx_geo ON attraction (longitude, latitude);

DROP TABLE IF EXISTS `attraction_terrain`;
CREATE TABLE `attraction_terrain` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `attraction_id` BIGINT  NOT NULL DEFAULT 0,
  `climb_height` INT NOT NULL DEFAULT 0,
  `step_count` INT NOT NULL DEFAULT 0,
  `walk_distance` DECIMAL(6,2) NOT NULL DEFAULT 0.00,
  `slope_level` TINYINT NOT NULL DEFAULT 1,
  `difficulty` TINYINT NOT NULL DEFAULT 1,
  `has_ramp` TINYINT NOT NULL DEFAULT 0,
  `wheelchair_ok` TINYINT NOT NULL DEFAULT 0,
  `elder_friendly` TINYINT NOT NULL DEFAULT 1,
  `child_friendly` TINYINT NOT NULL DEFAULT 1,
  `signal_level` TINYINT NOT NULL DEFAULT 2,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX attraction_terrain_uk_attraction ON attraction_terrain (attraction_id);
CREATE INDEX attraction_terrain_idx_difficulty ON attraction_terrain (difficulty);

DROP TABLE IF EXISTS `rural_resource`;
CREATE TABLE `rural_resource` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `resource_code` VARCHAR(32) NOT NULL,
  `resource_name` VARCHAR(64) NOT NULL,
  `spot_id` BIGINT  DEFAULT NULL,
  `county` VARCHAR(32) DEFAULT NULL,
  `town` VARCHAR(32) DEFAULT NULL,
  `village` VARCHAR(32) DEFAULT NULL,
  `resource_type` TINYINT NOT NULL DEFAULT 1,
  `host_farmer_id` BIGINT  DEFAULT NULL,
  `farmer_count` INT NOT NULL DEFAULT 0,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `price_from` DECIMAL(10,2) DEFAULT NULL,
  `cover_media_id` BIGINT  DEFAULT NULL,
  `intro` VARCHAR(2000) DEFAULT NULL,
  `best_season` VARCHAR(64) DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX rural_resource_uk_resource_code ON rural_resource (resource_code);
CREATE INDEX rural_resource_idx_county ON rural_resource (county);
CREATE INDEX rural_resource_idx_type ON rural_resource (resource_type);
CREATE INDEX rural_resource_idx_status ON rural_resource (status);

DROP TABLE IF EXISTS `content_article`;
CREATE TABLE `content_article` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `title` VARCHAR(128) NOT NULL,
  `category` TINYINT NOT NULL DEFAULT 1,
  `spot_id` BIGINT  DEFAULT NULL,
  `cover_media_id` BIGINT  DEFAULT NULL,
  `summary` VARCHAR(255) DEFAULT NULL,
  `content` VARCHAR(4000) DEFAULT NULL,
  `tags` VARCHAR(1000) DEFAULT NULL,
  `author_id` BIGINT  DEFAULT NULL,
  `publish_status` TINYINT NOT NULL DEFAULT 0,
  `is_top` TINYINT NOT NULL DEFAULT 0,
  `published_at` DATETIME DEFAULT NULL,
  `view_count` INT NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE INDEX content_article_idx_category_status ON content_article (category, publish_status);
CREATE INDEX content_article_idx_published ON content_article (published_at);

DROP TABLE IF EXISTS `media_asset`;
CREATE TABLE `media_asset` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `file_name` VARCHAR(128) NOT NULL,
  `file_url` VARCHAR(500) NOT NULL,
  `file_type` TINYINT NOT NULL DEFAULT 0,
  `mime_type` VARCHAR(64) DEFAULT NULL,
  `file_size` BIGINT  NOT NULL DEFAULT 0,
  `biz_type` VARCHAR(32) DEFAULT NULL,
  `biz_id` BIGINT  DEFAULT NULL,
  `uploader_id` BIGINT  DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE INDEX media_asset_idx_biz_type_biz_id ON media_asset (biz_type, biz_id);
CREATE INDEX media_asset_idx_file_type ON media_asset (file_type);

DROP TABLE IF EXISTS `device`;
CREATE TABLE `device` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `device_code` VARCHAR(64) NOT NULL,
  `device_name` VARCHAR(64) NOT NULL,
  `device_type` TINYINT NOT NULL DEFAULT 1,
  `spot_id` BIGINT  DEFAULT NULL,
  `zone_id` BIGINT  DEFAULT NULL,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `ip_address` VARCHAR(45) DEFAULT NULL,
  `mac_address` VARCHAR(32) DEFAULT NULL,
  `firmware_version` VARCHAR(32) DEFAULT NULL,
  `cover_radius` INT DEFAULT NULL,
  `accuracy` DECIMAL(5,2) DEFAULT NULL,
  `install_time` DATETIME DEFAULT NULL,
  `online_status` TINYINT NOT NULL DEFAULT 0,
  `last_heartbeat_at` DATETIME DEFAULT NULL,
  `cache_pending_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX device_uk_device_code ON device (device_code);
CREATE INDEX device_idx_spot_zone ON device (spot_id, zone_id);
CREATE INDEX device_idx_online ON device (online_status);

DROP TABLE IF EXISTS `device_status_log`;
CREATE TABLE `device_status_log` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `device_id` BIGINT  NOT NULL DEFAULT 0,
  `online_status` TINYINT NOT NULL DEFAULT 0,
  `signal_strength` INT DEFAULT NULL,
  `cache_pending_count` INT NOT NULL DEFAULT 0,
  `cpu_usage` DECIMAL(5,2) DEFAULT NULL,
  `report_at` DATETIME NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX device_status_log_idx_device_id_report_at ON device_status_log (device_id, report_at);

DROP TABLE IF EXISTS `traffic_raw_record`;
CREATE TABLE `traffic_raw_record` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `device_id` BIGINT  NOT NULL DEFAULT 0,
  `spot_id` BIGINT  NOT NULL DEFAULT 0,
  `zone_id` BIGINT  DEFAULT NULL,
  `record_type` TINYINT NOT NULL DEFAULT 1,
  `device_record_id` VARCHAR(64) NOT NULL,
  `visitor_count` INT NOT NULL DEFAULT 0,
  `collect_time` DATETIME NOT NULL,
  `upload_time` DATETIME DEFAULT NULL,
  `is_cached` TINYINT NOT NULL DEFAULT 0,
  `sync_status` TINYINT NOT NULL DEFAULT 1,
  `payload` VARCHAR(1000) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX traffic_raw_record_uk_device_record ON traffic_raw_record (device_id, device_record_id);
CREATE INDEX traffic_raw_record_idx_spot_time ON traffic_raw_record (spot_id, collect_time);
CREATE INDEX traffic_raw_record_idx_sync ON traffic_raw_record (sync_status, created_at);

DROP TABLE IF EXISTS `traffic_flow_stat`;
CREATE TABLE `traffic_flow_stat` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `spot_id` BIGINT  NOT NULL DEFAULT 0,
  `zone_id` BIGINT  DEFAULT NULL,
  `stat_date` DATE NOT NULL,
  `stat_hour` TINYINT NOT NULL DEFAULT 0,
  `in_count` INT NOT NULL DEFAULT 0,
  `out_count` INT NOT NULL DEFAULT 0,
  `current_count` INT NOT NULL DEFAULT 0,
  `peak_count` INT NOT NULL DEFAULT 0,
  `capacity_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `data_source` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX traffic_flow_stat_uk_spot_zone_hour ON traffic_flow_stat (spot_id, zone_id, stat_date, stat_hour);
CREATE INDEX traffic_flow_stat_idx_date ON traffic_flow_stat (stat_date);

DROP TABLE IF EXISTS `traffic_heat_stat`;
CREATE TABLE `traffic_heat_stat` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `spot_id` BIGINT  NOT NULL DEFAULT 0,
  `zone_id` BIGINT  NOT NULL DEFAULT 0,
  `stat_date` DATE NOT NULL,
  `stat_hour` TINYINT NOT NULL DEFAULT 0,
  `people_count` INT NOT NULL DEFAULT 0,
  `heat_score` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `density_level` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX traffic_heat_stat_uk_zone_hour ON traffic_heat_stat (zone_id, stat_date, stat_hour);
CREATE INDEX traffic_heat_stat_idx_spot_date ON traffic_heat_stat (spot_id, stat_date);

DROP TABLE IF EXISTS `traffic_alert`;
CREATE TABLE `traffic_alert` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `spot_id` BIGINT  NOT NULL DEFAULT 0,
  `zone_id` BIGINT  DEFAULT NULL,
  `alert_type` TINYINT NOT NULL DEFAULT 1,
  `alert_level` TINYINT NOT NULL DEFAULT 1,
  `alert_title` VARCHAR(128) NOT NULL,
  `alert_content` VARCHAR(500) DEFAULT NULL,
  `threshold_value` DECIMAL(10,2) DEFAULT NULL,
  `actual_value` DECIMAL(10,2) DEFAULT NULL,
  `suggest_action` VARCHAR(500) DEFAULT NULL,
  `handle_status` TINYINT NOT NULL DEFAULT 0,
  `handler_id` BIGINT  DEFAULT NULL,
  `handled_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX traffic_alert_idx_spot_status ON traffic_alert (spot_id, handle_status);
CREATE INDEX traffic_alert_idx_created ON traffic_alert (created_at);

DROP TABLE IF EXISTS `visitor_tag`;
CREATE TABLE `visitor_tag` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `tag_code` VARCHAR(32) NOT NULL,
  `tag_name` VARCHAR(32) NOT NULL,
  `tag_group` TINYINT NOT NULL DEFAULT 2,
  `tag_weight` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX visitor_tag_uk_tag_code ON visitor_tag (tag_code);
CREATE INDEX visitor_tag_idx_group ON visitor_tag (tag_group);

DROP TABLE IF EXISTS `visitor_portrait`;
CREATE TABLE `visitor_portrait` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `stat_period` VARCHAR(16) NOT NULL,
  `gender` TINYINT DEFAULT NULL,
  `age_range` VARCHAR(16) DEFAULT NULL,
  `age_value` TINYINT DEFAULT NULL,
  `source_province` VARCHAR(32) DEFAULT NULL,
  `source_city` VARCHAR(32) DEFAULT NULL,
  `travel_type` TINYINT DEFAULT NULL,
  `persona_type` TINYINT DEFAULT NULL,
  `power_level` TINYINT DEFAULT NULL,
  `crowd_sensitive` DECIMAL(4,2) DEFAULT NULL,
  `prefer_attraction_ids` VARCHAR(1000) DEFAULT NULL,
  `prefer_categories` VARCHAR(1000) DEFAULT NULL,
  `tag_codes` VARCHAR(1000) DEFAULT NULL,
  `visit_count` INT NOT NULL DEFAULT 0,
  `avg_stay_days` DECIMAL(4,1) NOT NULL DEFAULT 0.0,
  `order_count` INT NOT NULL DEFAULT 0,
  `total_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `avg_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `rural_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `last_active_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX visitor_portrait_uk_user_period ON visitor_portrait (user_id, stat_period);
CREATE INDEX visitor_portrait_idx_persona ON visitor_portrait (persona_type);
CREATE INDEX visitor_portrait_idx_source ON visitor_portrait (source_province);

DROP TABLE IF EXISTS `algo_task`;
CREATE TABLE `algo_task` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `task_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT  DEFAULT NULL,
  `route_id` BIGINT  DEFAULT NULL,
  `task_type` TINYINT NOT NULL DEFAULT 1,
  `input_params` VARCHAR(1000) DEFAULT NULL,
  `constraints` VARCHAR(1000) DEFAULT NULL,
  `population_size` INT NOT NULL DEFAULT 120,
  `max_generation` INT NOT NULL DEFAULT 80,
  `actual_generation` INT DEFAULT NULL,
  `best_fitness` DECIMAL(6,4) DEFAULT NULL,
  `result_count` INT NOT NULL DEFAULT 3,
  `cost_ms` INT DEFAULT NULL,
  `engine` TINYINT NOT NULL DEFAULT 1,
  `status` TINYINT NOT NULL DEFAULT 1,
  `error_msg` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `finished_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX algo_task_uk_task_no ON algo_task (task_no);
CREATE INDEX algo_task_idx_user_time ON algo_task (user_id, created_at);
CREATE INDEX algo_task_idx_status ON algo_task (status);

DROP TABLE IF EXISTS `user_route`;
CREATE TABLE `user_route` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `route_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `route_name` VARCHAR(64) NOT NULL,
  `persona_type` TINYINT NOT NULL DEFAULT 1,
  `persona_tags` VARCHAR(1000) DEFAULT NULL,
  `travel_date` DATE DEFAULT NULL,
  `day_count` DECIMAL(3,1) NOT NULL DEFAULT 1.0,
  `budget_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `power_level` TINYINT NOT NULL DEFAULT 1,
  `prefer_attraction_ids` VARCHAR(1000) DEFAULT NULL,
  `strategy_type` TINYINT NOT NULL DEFAULT 1,
  `total_hours` DECIMAL(4,1) NOT NULL DEFAULT 0.0,
  `total_cost` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `total_walk_km` DECIMAL(5,1) NOT NULL DEFAULT 0.0,
  `total_climb_m` INT NOT NULL DEFAULT 0,
  `crowd_level` TINYINT NOT NULL DEFAULT 2,
  `match_score` DECIMAL(4,1) NOT NULL DEFAULT 0.0,
  `algo_task_id` BIGINT  DEFAULT NULL,
  `plan_status` TINYINT NOT NULL DEFAULT 2,
  `is_saved` TINYINT NOT NULL DEFAULT 0,
  `is_shared` TINYINT NOT NULL DEFAULT 0,
  `share_code` VARCHAR(32) DEFAULT NULL,
  `source` TINYINT NOT NULL DEFAULT 1,
  `is_recommended` TINYINT NOT NULL DEFAULT 0,
  `chain_record_id` BIGINT  DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX user_route_uk_route_no ON user_route (route_no);
CREATE INDEX user_route_idx_user_status ON user_route (user_id, plan_status);
CREATE INDEX user_route_idx_created ON user_route (created_at);

DROP TABLE IF EXISTS `route_item`;
CREATE TABLE `route_item` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `route_id` BIGINT  NOT NULL DEFAULT 0,
  `seq_no` INT NOT NULL DEFAULT 0,
  `item_type` TINYINT NOT NULL DEFAULT 1,
  `attraction_id` BIGINT  DEFAULT NULL,
  `rural_resource_id` BIGINT  DEFAULT NULL,
  `product_id` BIGINT  DEFAULT NULL,
  `item_name` VARCHAR(64) NOT NULL,
  `start_time` TIME DEFAULT NULL,
  `end_time` TIME DEFAULT NULL,
  `stay_minutes` INT NOT NULL DEFAULT 0,
  `cost_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `walk_distance` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `climb_height` INT NOT NULL DEFAULT 0,
  `transport_mode` TINYINT NOT NULL DEFAULT 1,
  `crowd_level` TINYINT NOT NULL DEFAULT 2,
  `tip_text` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX route_item_uk_route_seq ON route_item (route_id, seq_no);
CREATE INDEX route_item_idx_attraction ON route_item (attraction_id);

DROP TABLE IF EXISTS `offline_package`;
CREATE TABLE `offline_package` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `package_type` TINYINT NOT NULL DEFAULT 0,
  `biz_id` BIGINT  DEFAULT NULL,
  `area_code` VARCHAR(32) DEFAULT NULL,
  `file_url` VARCHAR(500) DEFAULT NULL,
  `file_size` BIGINT  NOT NULL DEFAULT 0,
  `cache_status` TINYINT NOT NULL DEFAULT 0,
  `downloaded_at` DATETIME DEFAULT NULL,
  `expire_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX offline_package_idx_user_id_package_type ON offline_package (user_id, package_type);
CREATE INDEX offline_package_idx_expire_at ON offline_package (expire_at);

DROP TABLE IF EXISTS `merchant_apply`;
CREATE TABLE `merchant_apply` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `apply_no` VARCHAR(32) NOT NULL,
  `apply_type` TINYINT NOT NULL DEFAULT 1,
  `subject_name` VARCHAR(64) NOT NULL,
  `contact_name` VARCHAR(32) NOT NULL,
  `contact_phone` VARCHAR(20) NOT NULL,
  `id_card_hash` VARCHAR(64) DEFAULT NULL,
  `business_license_no` VARCHAR(64) DEFAULT NULL,
  `license_file_ids` VARCHAR(1000) DEFAULT NULL,
  `id_card_file_ids` VARCHAR(1000) DEFAULT NULL,
  `spot_id` BIGINT  DEFAULT NULL,
  `county` VARCHAR(32) DEFAULT NULL,
  `town` VARCHAR(32) DEFAULT NULL,
  `village` VARCHAR(32) DEFAULT NULL,
  `main_category` VARCHAR(64) DEFAULT NULL,
  `apply_desc` VARCHAR(500) DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `reject_reason` VARCHAR(255) DEFAULT NULL,
  `auditor_id` BIGINT  DEFAULT NULL,
  `audit_time` DATETIME DEFAULT NULL,
  `chain_record_id` BIGINT  DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX merchant_apply_uk_apply_no ON merchant_apply (apply_no);
CREATE INDEX merchant_apply_idx_status_time ON merchant_apply (status, created_at);
CREATE INDEX merchant_apply_idx_apply_type ON merchant_apply (apply_type);

DROP TABLE IF EXISTS `merchant`;
CREATE TABLE `merchant` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `merchant_code` VARCHAR(32) NOT NULL,
  `merchant_name` VARCHAR(64) NOT NULL,
  `merchant_type` TINYINT NOT NULL DEFAULT 1,
  `user_id` BIGINT  DEFAULT NULL,
  `apply_id` BIGINT  DEFAULT NULL,
  `contact_name` VARCHAR(32) DEFAULT NULL,
  `contact_phone` VARCHAR(20) DEFAULT NULL,
  `spot_id` BIGINT  DEFAULT NULL,
  `address` VARCHAR(255) DEFAULT NULL,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `license_no` VARCHAR(64) DEFAULT NULL,
  `license_expire_date` DATE DEFAULT NULL,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 6.00,
  `settle_account` VARCHAR(64) DEFAULT NULL,
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0,
  `order_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX merchant_uk_merchant_code ON merchant (merchant_code);
CREATE INDEX merchant_idx_spot ON merchant (spot_id);
CREATE INDEX merchant_idx_merchant_type_status ON merchant (merchant_type, status);

DROP TABLE IF EXISTS `farmer`;
CREATE TABLE `farmer` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `farmer_code` VARCHAR(32) NOT NULL,
  `farmer_name` VARCHAR(64) NOT NULL,
  `user_id` BIGINT  DEFAULT NULL,
  `apply_id` BIGINT  DEFAULT NULL,
  `id_card_hash` VARCHAR(64) DEFAULT NULL,
  `phone` VARCHAR(20) DEFAULT NULL,
  `county` VARCHAR(32) DEFAULT NULL,
  `town` VARCHAR(32) DEFAULT NULL,
  `village` VARCHAR(32) DEFAULT NULL,
  `farmer_type` TINYINT NOT NULL DEFAULT 1,
  `main_products` VARCHAR(1000) DEFAULT NULL,
  `land_area` DECIMAL(10,2) DEFAULT NULL,
  `rural_resource_id` BIGINT  DEFAULT NULL,
  `cooperative_name` VARCHAR(64) DEFAULT NULL,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 10.00,
  `settle_account` VARCHAR(64) DEFAULT NULL,
  `verify_status` TINYINT NOT NULL DEFAULT 0,
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0,
  `order_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX farmer_uk_farmer_code ON farmer (farmer_code);
CREATE INDEX farmer_idx_county ON farmer (county);
CREATE INDEX farmer_idx_resource ON farmer (rural_resource_id);

DROP TABLE IF EXISTS `shop`;
CREATE TABLE `shop` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `shop_code` VARCHAR(32) NOT NULL,
  `shop_name` VARCHAR(64) NOT NULL,
  `owner_type` TINYINT NOT NULL DEFAULT 1,
  `merchant_id` BIGINT  DEFAULT NULL,
  `farmer_id` BIGINT  DEFAULT NULL,
  `shop_type` TINYINT NOT NULL DEFAULT 1,
  `spot_id` BIGINT  DEFAULT NULL,
  `rural_resource_id` BIGINT  DEFAULT NULL,
  `logo_media_id` BIGINT  DEFAULT NULL,
  `intro` VARCHAR(500) DEFAULT NULL,
  `contact_phone` VARCHAR(20) DEFAULT NULL,
  `service_area` VARCHAR(128) DEFAULT NULL,
  `deliver_type` TINYINT NOT NULL DEFAULT 1,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 10.00,
  `score` DECIMAL(2,1) NOT NULL DEFAULT 5.0,
  `order_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX shop_uk_shop_code ON shop (shop_code);
CREATE INDEX shop_idx_owner ON shop (owner_type, merchant_id, farmer_id);
CREATE INDEX shop_idx_spot ON shop (spot_id);

DROP TABLE IF EXISTS `product`;
CREATE TABLE `product` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `product_code` VARCHAR(32) NOT NULL,
  `shop_id` BIGINT  NOT NULL DEFAULT 0,
  `product_name` VARCHAR(128) NOT NULL,
  `product_type` TINYINT NOT NULL DEFAULT 1,
  `category_code` VARCHAR(32) DEFAULT NULL,
  `cover_media_id` BIGINT  DEFAULT NULL,
  `images` VARCHAR(1000) DEFAULT NULL,
  `detail` VARCHAR(4000) DEFAULT NULL,
  `price` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `market_price` DECIMAL(10,2) DEFAULT NULL,
  `unit` VARCHAR(16) DEFAULT NULL,
  `stock` INT NOT NULL DEFAULT 0,
  `sold_count` INT NOT NULL DEFAULT 0,
  `is_farmer_direct` TINYINT NOT NULL DEFAULT 0,
  `origin_place` VARCHAR(64) DEFAULT NULL,
  `shelf_life` VARCHAR(32) DEFAULT NULL,
  `delivery_note` VARCHAR(255) DEFAULT NULL,
  `audit_status` TINYINT NOT NULL DEFAULT 0,
  `audit_remark` VARCHAR(255) DEFAULT NULL,
  `auditor_id` BIGINT  DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `sort_no` INT NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX product_uk_product_code ON product (product_code);
CREATE INDEX product_idx_shop_status ON product (shop_id, status);
CREATE INDEX product_idx_type_audit ON product (product_type, audit_status);
CREATE INDEX product_idx_direct ON product (is_farmer_direct);

DROP TABLE IF EXISTS `product_sku`;
CREATE TABLE `product_sku` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `product_id` BIGINT  NOT NULL DEFAULT 0,
  `sku_code` VARCHAR(32) NOT NULL,
  `spec_name` VARCHAR(64) NOT NULL,
  `price` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `stock` INT NOT NULL DEFAULT 0,
  `sold_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX product_sku_uk_sku_code ON product_sku (sku_code);
CREATE INDEX product_sku_idx_product ON product_sku (product_id);

DROP TABLE IF EXISTS `biz_order`;
CREATE TABLE `biz_order` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `order_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `order_type` TINYINT NOT NULL DEFAULT 1,
  `spot_id` BIGINT  DEFAULT NULL,
  `total_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `discount_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `pay_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `owner_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `has_farmer_item` TINYINT NOT NULL DEFAULT 0,
  `pay_status` TINYINT NOT NULL DEFAULT 0,
  `order_status` TINYINT NOT NULL DEFAULT 0,
  `refund_status` TINYINT NOT NULL DEFAULT 0,
  `channel` TINYINT NOT NULL DEFAULT 1,
  `contact_name` VARCHAR(32) DEFAULT NULL,
  `contact_phone` VARCHAR(20) DEFAULT NULL,
  `travel_date` DATE DEFAULT NULL,
  `visitor_count` INT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) DEFAULT NULL,
  `cancel_reason` VARCHAR(255) DEFAULT NULL,
  `chain_record_id` BIGINT  DEFAULT NULL,
  `paid_at` DATETIME DEFAULT NULL,
  `finished_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX biz_order_uk_order_no ON biz_order (order_no);
CREATE INDEX biz_order_idx_user_status ON biz_order (user_id, order_status);
CREATE INDEX biz_order_idx_spot_created ON biz_order (spot_id, created_at);
CREATE INDEX biz_order_idx_pay_status ON biz_order (pay_status);
CREATE INDEX biz_order_idx_created ON biz_order (created_at);

DROP TABLE IF EXISTS `order_item`;
CREATE TABLE `order_item` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT  NOT NULL DEFAULT 0,
  `order_no` VARCHAR(32) NOT NULL,
  `product_id` BIGINT  NOT NULL DEFAULT 0,
  `sku_id` BIGINT  DEFAULT NULL,
  `shop_id` BIGINT  NOT NULL DEFAULT 0,
  `owner_type` TINYINT NOT NULL DEFAULT 1,
  `owner_id` BIGINT  NOT NULL DEFAULT 0,
  `owner_name` VARCHAR(64) DEFAULT NULL,
  `product_name` VARCHAR(128) NOT NULL,
  `spec_name` VARCHAR(64) DEFAULT NULL,
  `unit_price` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `quantity` INT NOT NULL DEFAULT 1,
  `amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `owner_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `use_date` DATE DEFAULT NULL,
  `use_status` TINYINT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX order_item_idx_order ON order_item (order_id);
CREATE INDEX order_item_idx_product ON order_item (product_id);
CREATE INDEX order_item_idx_owner ON order_item (owner_type, owner_id);
CREATE INDEX order_item_idx_use_date ON order_item (use_date);

DROP TABLE IF EXISTS `payment_record`;
CREATE TABLE `payment_record` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `pay_no` VARCHAR(32) NOT NULL,
  `order_id` BIGINT  NOT NULL DEFAULT 0,
  `order_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT  NOT NULL DEFAULT 0,
  `pay_channel` TINYINT NOT NULL DEFAULT 1,
  `transaction_id` VARCHAR(64) DEFAULT NULL,
  `amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `pay_status` TINYINT NOT NULL DEFAULT 0,
  `pay_time` DATETIME DEFAULT NULL,
  `notify_time` DATETIME DEFAULT NULL,
  `raw_response` VARCHAR(1000) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX payment_record_uk_pay_no ON payment_record (pay_no);
CREATE INDEX payment_record_idx_order ON payment_record (order_id);
CREATE INDEX payment_record_idx_transaction ON payment_record (transaction_id);
CREATE INDEX payment_record_idx_pay_time ON payment_record (pay_time);

DROP TABLE IF EXISTS `refund_record`;
CREATE TABLE `refund_record` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `refund_no` VARCHAR(32) NOT NULL,
  `order_id` BIGINT  NOT NULL DEFAULT 0,
  `payment_id` BIGINT  DEFAULT NULL,
  `refund_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `refund_type` TINYINT NOT NULL DEFAULT 1,
  `refund_reason` VARCHAR(255) DEFAULT NULL,
  `apply_user_id` BIGINT  DEFAULT NULL,
  `audit_status` TINYINT NOT NULL DEFAULT 0,
  `auditor_id` BIGINT  DEFAULT NULL,
  `refund_status` TINYINT NOT NULL DEFAULT 0,
  `third_refund_no` VARCHAR(64) DEFAULT NULL,
  `refund_time` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX refund_record_uk_refund_no ON refund_record (refund_no);
CREATE INDEX refund_record_idx_order ON refund_record (order_id);
CREATE INDEX refund_record_idx_status ON refund_record (refund_status);

DROP TABLE IF EXISTS `commission_rule`;
CREATE TABLE `commission_rule` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `rule_code` VARCHAR(32) NOT NULL,
  `rule_name` VARCHAR(64) NOT NULL,
  `biz_type` TINYINT NOT NULL DEFAULT 1,
  `owner_type` TINYINT NOT NULL DEFAULT 1,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `settle_period` TINYINT NOT NULL DEFAULT 2,
  `effective_from` DATE NOT NULL,
  `effective_to` DATE DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX commission_rule_uk_rule_code ON commission_rule (rule_code);
CREATE INDEX commission_rule_idx_biz_owner ON commission_rule (biz_type, owner_type);

DROP TABLE IF EXISTS `settlement_batch`;
CREATE TABLE `settlement_batch` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `batch_no` VARCHAR(32) NOT NULL,
  `owner_type` TINYINT NOT NULL DEFAULT 1,
  `owner_id` BIGINT  NOT NULL DEFAULT 0,
  `owner_name` VARCHAR(64) DEFAULT NULL,
  `period_start` DATE NOT NULL,
  `period_end` DATE NOT NULL,
  `order_count` INT NOT NULL DEFAULT 0,
  `total_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `commission_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `settle_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `settle_status` TINYINT NOT NULL DEFAULT 0,
  `settle_time` DATETIME DEFAULT NULL,
  `operator_id` BIGINT  DEFAULT NULL,
  `chain_record_id` BIGINT  DEFAULT NULL,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX settlement_batch_uk_batch_no ON settlement_batch (batch_no);
CREATE INDEX settlement_batch_idx_owner ON settlement_batch (owner_type, owner_id);
CREATE INDEX settlement_batch_idx_status ON settlement_batch (settle_status);
CREATE INDEX settlement_batch_idx_period ON settlement_batch (period_start, period_end);

DROP TABLE IF EXISTS `settlement_detail`;
CREATE TABLE `settlement_detail` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT  NOT NULL DEFAULT 0,
  `order_id` BIGINT  NOT NULL DEFAULT 0,
  `order_no` VARCHAR(32) NOT NULL,
  `order_item_id` BIGINT  DEFAULT NULL,
  `biz_type` TINYINT NOT NULL DEFAULT 1,
  `order_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `commission_rate` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  `commission_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `settle_amount` DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX settlement_detail_idx_batch ON settlement_detail (batch_id);
CREATE INDEX settlement_detail_idx_order ON settlement_detail (order_id);

DROP TABLE IF EXISTS `blockchain_record`;
CREATE TABLE `blockchain_record` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `record_no` VARCHAR(32) NOT NULL,
  `biz_type` TINYINT NOT NULL DEFAULT 1,
  `biz_id` BIGINT  NOT NULL DEFAULT 0,
  `biz_no` VARCHAR(64) DEFAULT NULL,
  `data_summary` VARCHAR(255) DEFAULT NULL,
  `data_hash` VARCHAR(128) NOT NULL,
  `prev_hash` VARCHAR(128) DEFAULT NULL,
  `block_height` BIGINT  DEFAULT NULL,
  `tx_hash` VARCHAR(128) DEFAULT NULL,
  `chain_status` TINYINT NOT NULL DEFAULT 0,
  `confirm_time` DATETIME DEFAULT NULL,
  `cost_ms` INT DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX blockchain_record_uk_record_no ON blockchain_record (record_no);
CREATE UNIQUE INDEX blockchain_record_uk_data_hash ON blockchain_record (data_hash);
CREATE INDEX blockchain_record_idx_biz ON blockchain_record (biz_type, biz_id);
CREATE INDEX blockchain_record_idx_block_height ON blockchain_record (block_height);
CREATE INDEX blockchain_record_idx_chain_status ON blockchain_record (chain_status);

DROP TABLE IF EXISTS `audit_log`;
CREATE TABLE `audit_log` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  DEFAULT NULL,
  `user_name` VARCHAR(64) DEFAULT NULL,
  `user_type` TINYINT DEFAULT NULL,
  `module` VARCHAR(32) DEFAULT NULL,
  `action` TINYINT NOT NULL DEFAULT 1,
  `biz_type` VARCHAR(32) DEFAULT NULL,
  `biz_id` BIGINT  DEFAULT NULL,
  `before_data` VARCHAR(1000) DEFAULT NULL,
  `after_data` VARCHAR(1000) DEFAULT NULL,
  `operation_ip` VARCHAR(45) DEFAULT NULL,
  `user_agent` VARCHAR(255) DEFAULT NULL,
  `result` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX audit_log_idx_user_time ON audit_log (user_id, created_at);
CREATE INDEX audit_log_idx_module_time ON audit_log (module, created_at);
CREATE INDEX audit_log_idx_biz ON audit_log (biz_type, biz_id);

DROP TABLE IF EXISTS `sys_config`;
CREATE TABLE `sys_config` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `config_key` VARCHAR(64) NOT NULL,
  `config_value` VARCHAR(1000) DEFAULT NULL,
  `config_group` VARCHAR(32) NOT NULL DEFAULT 'basic',
  `config_name` VARCHAR(64) NOT NULL,
  `remark` VARCHAR(255) DEFAULT NULL,
  `updated_by` BIGINT  DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX sys_config_uk_config_key ON sys_config (config_key);
CREATE INDEX sys_config_idx_group ON sys_config (config_group);

DROP TABLE IF EXISTS `sys_message`;
CREATE TABLE `sys_message` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `title` VARCHAR(128) NOT NULL,
  `content` VARCHAR(1000) DEFAULT NULL,
  `msg_type` TINYINT NOT NULL DEFAULT 1,
  `target_type` TINYINT NOT NULL DEFAULT 1,
  `target_id` BIGINT  DEFAULT NULL,
  `sender_id` BIGINT  DEFAULT NULL,
  `sender_name` VARCHAR(32) DEFAULT NULL,
  `sent_count` INT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 1,
  `sent_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX sys_message_idx_type ON sys_message (msg_type);
CREATE INDEX sys_message_idx_sent ON sys_message (sent_at);

DROP TABLE IF EXISTS `user_favorite`;
CREATE TABLE `user_favorite` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  NOT NULL,
  `biz_type` TINYINT NOT NULL DEFAULT 1,
  `biz_id` BIGINT  DEFAULT NULL,
  `biz_no` VARCHAR(64) DEFAULT NULL,
  `biz_name` VARCHAR(128) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE UNIQUE INDEX user_favorite_uk_user_biz ON user_favorite (user_id, biz_type, biz_no, biz_id);
CREATE INDEX user_favorite_idx_user ON user_favorite (user_id);

DROP TABLE IF EXISTS `visitor_feedback`;
CREATE TABLE `visitor_feedback` (

  `id` BIGINT  NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT  DEFAULT NULL,
  `contact` VARCHAR(64) DEFAULT NULL,
  `fb_type` TINYINT NOT NULL DEFAULT 1,
  `content` VARCHAR(1000) NOT NULL,
  `images` VARCHAR(1000) DEFAULT NULL,
  `spot_id` BIGINT  DEFAULT NULL,
  `status` TINYINT NOT NULL DEFAULT 0,
  `reply` VARCHAR(1000) DEFAULT NULL,
  `handler_id` BIGINT  DEFAULT NULL,
  `handled_at` DATETIME DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX visitor_feedback_idx_status ON visitor_feedback (status);
CREATE INDEX visitor_feedback_idx_user ON visitor_feedback (user_id);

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
DROP TABLE IF EXISTS `visitor_behavior_event`;
CREATE TABLE `visitor_behavior_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT DEFAULT NULL,
  `session_id` VARCHAR(64) DEFAULT NULL,
  `event_type` TINYINT NOT NULL DEFAULT 0,
  `biz_type` VARCHAR(32) DEFAULT NULL,
  `biz_id` BIGINT DEFAULT NULL,
  `spot_id` BIGINT DEFAULT NULL,
  `longitude` DECIMAL(10,6) DEFAULT NULL,
  `latitude` DECIMAL(10,6) DEFAULT NULL,
  `device_type` VARCHAR(32) DEFAULT NULL,
  `page_path` VARCHAR(128) DEFAULT NULL,
  `stay_seconds` INT DEFAULT NULL,
  `event_time` DATETIME NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
CREATE INDEX vbe_idx_user_time ON visitor_behavior_event (user_id, event_time);
CREATE INDEX vbe_idx_type_time ON visitor_behavior_event (event_type, event_time);
CREATE INDEX vbe_idx_spot ON visitor_behavior_event (spot_id);
