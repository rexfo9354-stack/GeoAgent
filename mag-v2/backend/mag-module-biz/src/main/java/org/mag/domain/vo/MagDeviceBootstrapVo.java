package org.mag.domain.vo;

import lombok.Data;
import org.mag.domain.entity.MagCalibCoeff;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagDeviceCert;
import org.mag.domain.entity.MagDeviceGroup;
import org.mag.domain.entity.MagTransferJob;

import java.util.List;
import java.util.Map;

/** 终端管控页一次性加载 */
@Data
public class MagDeviceBootstrapVo {

    private List<MagDevice> devices;
    private List<MagDeviceCert> certs;
    private List<MagDeviceGroup> groups;
    private List<MagTransferJob> transferJobs;
    private List<MagCalibCoeff> calibCoeffs;
    /** deviceId -> mission code（绑定任务列） */
    private Map<Long, String> deviceTasks;
    /** missionId -> mission code（回传 Tab 任务名） */
    private Map<Long, String> missionCodes;
}
