-- 服务端磁异常判定按「时间窗」拉取整窗磁测帧（不限定设备），
-- 既有 idx_mr_dev_time(device_id, ts) 无法覆盖，会退化成全表扫。
ALTER TABLE `mag_raw` ADD KEY `idx_mr_time` (`ts`);
