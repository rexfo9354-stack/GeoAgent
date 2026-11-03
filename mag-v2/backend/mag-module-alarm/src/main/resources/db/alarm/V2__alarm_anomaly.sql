-- 服务端磁异常判定：规则编码/版本、去重键、触发值、地理坐标、证据快照。
-- 目的：让「异常」从浏览器里的临时判定变成可落库、可回溯、可跨设备佐证的记录。
ALTER TABLE `alarm`
  ADD COLUMN `rule_code` varchar(48) DEFAULT NULL COMMENT '判定规则编码 MAG_AMP/MAG_RATE/MAG_GRADIENT，手工告警为空' AFTER `source`,
  ADD COLUMN `rule_version` varchar(32) DEFAULT NULL COMMENT '规则版本（阈值快照见 evidence），用于回溯当时判定依据' AFTER `rule_code`,
  ADD COLUMN `dedupe_key` varchar(191) DEFAULT NULL COMMENT '抑制窗口去重键 rule|dev{n}|{bucket}，同一事件只保留一条' AFTER `rule_version`,
  ADD COLUMN `metric_value` double DEFAULT NULL COMMENT '触发时的主要量值（AMP=nT 偏离，RATE=nT/s，GRADIENT=nT/m）' AFTER `dedupe_key`,
  ADD COLUMN `lon` decimal(10,7) DEFAULT NULL COMMENT '异常点经度（用于地图/空间查询）' AFTER `metric_value`,
  ADD COLUMN `lat` decimal(10,7) DEFAULT NULL COMMENT '异常点纬度' AFTER `lon`,
  ADD COLUMN `occurred_at` datetime(3) DEFAULT NULL COMMENT '首次判定时间（区别于入库时间 created_at）' AFTER `lat`,
  ADD COLUMN `last_seen_at` datetime(3) DEFAULT NULL COMMENT '最近一次仍被判定命中的时间，用于自动恢复' AFTER `occurred_at`,
  ADD COLUMN `occurrence_count` int NOT NULL DEFAULT '1' COMMENT '抑制窗口内命中次数' AFTER `last_seen_at`,
  ADD COLUMN `evidence` json DEFAULT NULL COMMENT '判定证据快照：基线/σ/得分/阈值/样本数/邻近佐证' AFTER `occurrence_count`,
  ADD UNIQUE KEY `uk_alarm_dedupe` (`dedupe_key`),
  ADD KEY `idx_alarm_rule_ts` (`rule_code`,`occurred_at`),
  ADD KEY `idx_alarm_geo` (`lat`,`lon`);
