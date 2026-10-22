package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.domain.mapper.MagPageMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 多维数据检索（移植旧栈 MagController dataList；契约 /mag/data/search（别名 /mag/data/list））。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/data")
public class MagDataController {

    private final MagPageMapper pageMapper;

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
        long total = pageMapper.countDataCatalogFiltered(taskCode, deviceSn, dataTypeVal, keywordVal);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("total", total);
        vo.put("page", safePage);
        vo.put("pageSize", safeSize);
        vo.put("rows", pageMapper.selectDataCatalogFiltered(taskCode, deviceSn, dataTypeVal, keywordVal, safeSize, offset));
        return R.ok(vo);
    }
}
