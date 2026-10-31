package org.mag.product.controller;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.product.mapper.MagCatalogMapper;
import org.mag.remote.DomainReadClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 多维数据检索。编目行只读 data_catalog，任务编号和设备序列号向领域进程补齐。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/data")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDataController {

    private final MagCatalogMapper catalogMapper;
    private final DomainReadClient reads;

    @GetMapping({"/search", "/list"})
    public R<Map<String, Object>> search(
        @RequestParam(required = false) String task,
        @RequestParam(required = false) String taskId,
        @RequestParam(required = false) String dev,
        @RequestParam(required = false) String deviceId,
        @RequestParam(required = false) String type,
        @RequestParam(required = false) String dataType,
        @RequestParam(required = false) String kw,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "50") int pageSize,
        @RequestParam(required = false) Integer size) {
        String taskCode = StringUtils.isNotBlank(task) ? task : taskId;
        String deviceSn = StringUtils.isNotBlank(dev) ? dev : deviceId;
        String dataTypeVal = StringUtils.isNotBlank(type) ? type : dataType;
        String keywordVal = StringUtils.isNotBlank(kw) ? kw : keyword;
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size != null ? size : pageSize, 1), 500);
        int offset = (safePage - 1) * safeSize;

        Map<Long, String> missionCodes = missionCodes();
        Map<Long, String> deviceSns = deviceSns();
        List<Long> missionIds = matchIds(missionCodes, taskCode);
        List<Long> deviceIds = matchIds(deviceSns, deviceSn);
        if ((StringUtils.isNotBlank(taskCode) && missionIds.isEmpty())
            || (StringUtils.isNotBlank(deviceSn) && deviceIds.isEmpty())) {
            return R.ok(page(0, safePage, safeSize, List.of()));
        }
        List<Long> kwMissions = StringUtils.isNotBlank(keywordVal) ? matchIds(missionCodes, keywordVal) : null;
        List<Long> kwDevices = StringUtils.isNotBlank(keywordVal) ? matchIds(deviceSns, keywordVal) : null;
        if (kwMissions != null && kwMissions.isEmpty()) {
            kwMissions = null;
        }
        if (kwDevices != null && kwDevices.isEmpty()) {
            kwDevices = null;
        }
        List<Long> missionFilter = StringUtils.isNotBlank(taskCode) ? missionIds : null;
        List<Long> deviceFilter = StringUtils.isNotBlank(deviceSn) ? deviceIds : null;
        long total = catalogMapper.count(dataTypeVal, missionFilter, deviceFilter, keywordVal, kwMissions, kwDevices);
        List<Map<String, Object>> rows = catalogMapper.search(
            dataTypeVal, missionFilter, deviceFilter, keywordVal, kwMissions, kwDevices, safeSize, offset);
        List<Map<String, Object>> filled = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            Long missionId = asLong(row.get("missionId"));
            Long devId = asLong(row.get("deviceId"));
            copy.put("missionCode", missionId == null ? null : missionCodes.get(missionId));
            copy.put("deviceSn", devId == null ? null : deviceSns.get(devId));
            copy.remove("missionId");
            copy.remove("deviceId");
            filled.add(copy);
        }
        return R.ok(page(total, safePage, safeSize, filled));
    }

    private Map<String, Object> page(long total, int page, int pageSize, List<Map<String, Object>> rows) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("total", total);
        vo.put("page", page);
        vo.put("pageSize", pageSize);
        vo.put("rows", rows);
        return vo;
    }

    private Map<Long, String> missionCodes() {
        Map<Long, String> codes = new LinkedHashMap<>();
        for (JsonNode row : reads.list("mission", "listScopedRecent", Map.of("limit", 500))) {
            if (row != null && row.hasNonNull("id")) {
                codes.put(row.get("id").asLong(), row.path("code").asText(""));
            }
        }
        return codes;
    }

    private Map<Long, String> deviceSns() {
        Map<Long, String> sns = new LinkedHashMap<>();
        for (JsonNode row : reads.list("device", "listActiveScoped", Map.of("limit", 500))) {
            if (row != null && row.hasNonNull("id")) {
                sns.put(row.get("id").asLong(), row.path("sn").asText(""));
            }
        }
        return sns;
    }

    private static List<Long> matchIds(Map<Long, String> labels, String needle) {
        if (StringUtils.isBlank(needle)) {
            return List.of();
        }
        String want = needle.toLowerCase(Locale.ROOT);
        List<Long> ids = new ArrayList<>();
        for (Map.Entry<Long, String> entry : labels.entrySet()) {
            if (entry.getValue() != null && entry.getValue().toLowerCase(Locale.ROOT).contains(want)) {
                ids.add(entry.getKey());
            }
        }
        return ids;
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
