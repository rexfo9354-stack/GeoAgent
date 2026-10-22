package org.mag.domain.vo;

import lombok.Data;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagCalibCoeff;
import org.mag.domain.entity.MagCoverageCell;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagDeviceCert;
import org.mag.domain.entity.MagDeviceGroup;
import org.mag.domain.entity.MagGwConnection;
import org.mag.domain.entity.MagMapProduct;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagMissionPlan;
import org.mag.domain.entity.MagProdJob;
import org.mag.domain.entity.MagSpatialObject;
import org.mag.domain.entity.MagTransferJob;

import java.util.List;

/**
 * 原型页一次性加载的业务数据包
 */
@Data
public class MagBootstrapVo {

    private List<MagMission> missions;
    private List<MagDevice> devices;
    private List<MagSpatialObject> spatials;
    private List<MagMapProduct> mapProducts;
    private List<MagAlarm> alarms;
    private List<MagCoverageCell> coverageCells;
    private List<MagProdJob> prodJobs;
    private List<MagCalibCoeff> calibCoeffs;
    private List<MagGwConnection> gwConnections;
    private List<MagTransferJob> transferJobs;
    private List<MagDeviceCert> deviceCerts;
    private List<MagDeviceGroup> deviceGroups;
    private List<MagMissionPlan> plans;
}
