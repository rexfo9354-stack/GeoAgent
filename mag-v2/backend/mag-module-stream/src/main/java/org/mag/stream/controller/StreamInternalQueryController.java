package org.mag.stream.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.mybatis.helper.InternalReads;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.stream.api.MagStreamQueryService;
import org.mag.stream.domain.mapper.MagFrameMapper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/stream")
public class StreamInternalQueryController {

    private final MagStreamQueryService queries;
    private final MagFrameMapper frameMapper;
    private final MagPageMapper pageMapper;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        return switch (op == null ? "" : op) {
            case "listTransferJobsRecent" -> queries.listTransferJobsRecent(limit);
            case "countFramesByDay" -> frameMapper.countFramesByDay(QueryArgs.time(body, "from"));
            case "countFramesSince" -> frameMapper.countFramesSince(QueryArgs.time(body, "from"));
            case "countSortiesSince" -> frameMapper.countSortiesSince(QueryArgs.time(body, "from"));
            case "findLastFrameAt" -> frameMapper.findLastFrameAt();
            case "listTrackPointsForPostgis" -> frameMapper.selectTrackPointsForPostgis();
            case "findQualityReportByTaskId" -> frameMapper.selectQualityReportByAlgoTask(QueryArgs.lng(body, "taskId"));
            case "listMagSeries" -> pageMapper.selectMagSeries(QueryArgs.lng(body, "missionId"), QueryArgs.lng(body, "deviceId"),
                QueryArgs.time(body, "from"), QueryArgs.time(body, "to"), QueryArgs.limit(body, 500));
            // 告警服务的服务端异常判定：按时间窗取磁测帧（含坐标）与各设备最新定位
            case "listMagWindow" -> frameMapper.selectMagWindow(QueryArgs.time(body, "from"),
                QueryArgs.time(body, "to"), QueryArgs.limit(body, 20_000));
            case "listLatestGnss" -> frameMapper.selectLatestGnssPositions();
            case "listImuSeries" -> pageMapper.selectImuSeries(QueryArgs.lng(body, "missionId"), QueryArgs.lng(body, "deviceId"),
                QueryArgs.time(body, "from"), QueryArgs.time(body, "to"), QueryArgs.limit(body, 500));
            case "listGnssSeries" -> pageMapper.selectGnssSeries(QueryArgs.lng(body, "missionId"), QueryArgs.lng(body, "deviceId"),
                QueryArgs.time(body, "from"), QueryArgs.time(body, "to"), QueryArgs.limit(body, 500));
            case "listReplayEventsByMission" -> pageMapper.selectReplayEventsByMission(QueryArgs.lng(body, "missionId"));
            default -> throw new ServiceException("未知遥测查询: " + op);
        };
    }
}
