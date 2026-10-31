package org.mag.domain.vo;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;

/**
 * 原型页一次性加载的业务数据包。列表是领域服务返回的 JSON，本进程不再持有实体类。
 */
@Data
public class MagBootstrapVo {

    private List<JsonNode> missions;
    private List<JsonNode> devices;
    private List<JsonNode> spatials;
    private List<JsonNode> mapProducts;
    private List<JsonNode> alarms;
    private List<JsonNode> coverageCells;
    private List<JsonNode> prodJobs;
    private List<JsonNode> calibCoeffs;
    private List<JsonNode> gwConnections;
    private List<JsonNode> transferJobs;
    private List<JsonNode> deviceCerts;
    private List<JsonNode> deviceGroups;
    private List<JsonNode> plans;
}
