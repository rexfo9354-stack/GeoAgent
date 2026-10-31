package org.mag.biz.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.biz.support.Jsons;
import org.mag.domain.vo.MagDeviceBootstrapVo;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

/**
 * 设备域 console 聚合视图（/mag/device/bootstrap）。
 */
@Service
@RequiredArgsConstructor
public class MagDeviceBootstrapService {

    private final DomainReadClient reads;

    public MagDeviceBootstrapVo bootstrap() {
        MagDeviceBootstrapVo vo = new MagDeviceBootstrapVo();
        vo.setDevices(reads.list("device", "listActiveScoped", Jsons.args("limit", 500)));
        vo.setCerts(reads.list("device", "listCerts", Jsons.args("limit", 500)));
        vo.setGroups(reads.list("device", "listGroupsWithMembers", Jsons.args("limit", 200)));
        vo.setTransferJobs(reads.list("stream", "listTransferJobsRecent", Jsons.args("limit", 200)));
        vo.setCalibCoeffs(reads.list("product", "listCalibCoeffsRecent", Jsons.args("limit", 200)));
        JsonNode tasks = reads.one("mission", "mapActiveDeviceTaskCodes", Jsons.args());
        JsonNode codes = reads.one("mission", "mapMissionCodes", Jsons.args("limit", 500));
        vo.setDeviceTasks(tasks);
        vo.setMissionCodes(codes);
        return vo;
    }
}
