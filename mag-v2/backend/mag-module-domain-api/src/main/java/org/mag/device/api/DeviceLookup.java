package org.mag.device.api;

import java.util.List;
import java.util.Optional;

/**
 * 按 SN / id 解析设备。设备进程内走库，其他进程走 mag-device-service。
 */
public interface DeviceLookup {

    Optional<DeviceRef> findBySn(String sn);

    Optional<DeviceRef> findById(Long id);

    List<DeviceRef> findBySns(List<String> sns);
}
