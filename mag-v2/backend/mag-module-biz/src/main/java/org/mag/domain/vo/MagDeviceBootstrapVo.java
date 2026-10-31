package org.mag.domain.vo;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;

/** 终端管控页一次性加载。列表和字典都是领域服务返回的 JSON。 */
@Data
public class MagDeviceBootstrapVo {

    private List<JsonNode> devices;
    private List<JsonNode> certs;
    private List<JsonNode> groups;
    private List<JsonNode> transferJobs;
    private List<JsonNode> calibCoeffs;
    /** deviceId -> mission code（绑定任务列） */
    private JsonNode deviceTasks;
    /** missionId -> mission code（回传 Tab 任务名） */
    private JsonNode missionCodes;
}
