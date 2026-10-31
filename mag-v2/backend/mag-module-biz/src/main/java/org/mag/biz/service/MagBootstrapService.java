package org.mag.biz.service;

import lombok.RequiredArgsConstructor;
import org.mag.biz.support.Jsons;
import org.mag.domain.vo.MagBootstrapVo;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

/**
 * 全局 bootstrap 数据包（13 表聚合；排序与条数上限与旧栈一致）。
 * 行数据来自各领域进程的内部查询口。
 */
@Service
@RequiredArgsConstructor
public class MagBootstrapService {

    private final DomainReadClient reads;

    public MagBootstrapVo loadBootstrap() {
        MagBootstrapVo vo = new MagBootstrapVo();
        vo.setMissions(reads.list("mission", "listScopedRecent", Jsons.args("projectId", null, "limit", 500)));
        vo.setDevices(reads.list("device", "listScopedRecent", Jsons.args("tenantId", null, "limit", 500)));
        vo.setSpatials(reads.list("spatial", "listRecent", Jsons.args("limit", 500)));
        vo.setMapProducts(reads.list("product", "listMapProductsRecent", Jsons.args("limit", 500)));
        vo.setAlarms(reads.list("alarm", "listRecent", Jsons.args("limit", 500)));
        vo.setCoverageCells(reads.list("spatial", "listCoverageCells", Jsons.args("limit", 5000)));
        vo.setProdJobs(reads.list("product", "listProdJobsByPriority", Jsons.args("limit", 500)));
        vo.setCalibCoeffs(reads.list("product", "listCalibCoeffsRecent", Jsons.args("limit", 500)));
        vo.setGwConnections(reads.list("device", "listRecentConnections", Jsons.args("limit", 500)));
        vo.setTransferJobs(reads.list("stream", "listTransferJobsRecent", Jsons.args("limit", 500)));
        vo.setDeviceCerts(reads.list("device", "listCerts", Jsons.args("limit", 500)));
        vo.setDeviceGroups(reads.list("device", "listGroupsWithMembers", Jsons.args("limit", 200)));
        vo.setPlans(reads.list("mission", "listPlansRecent", Jsons.args("limit", 200)));
        return vo;
    }
}
