package org.mag.device.api;

/**
 * 设备域公开查询视图。不含实体，调用方只拿这几个字段。
 *
 * @param id       设备 id
 * @param sn       设备序列号
 * @param model    设备型号
 * @param tenantId 租户
 * @param deptId   归属部门
 * @param status   台账状态
 */
public record DeviceRef(Long id, String sn, String model, Long tenantId, Long deptId, String status) {
}
