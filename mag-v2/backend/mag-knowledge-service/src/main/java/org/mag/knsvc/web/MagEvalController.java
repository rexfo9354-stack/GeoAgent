package org.mag.knsvc.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.knsvc.mapper.EvalMapper;
import org.mag.knsvc.service.MagKnowledgeService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 检索评测 API（/knowledge/v1/eval/**，经 MagKnowledgeKeyFilter 鉴权，阶段4-F）。
 * 指标：top1 命中率 = 期望文档标题精确匹配检索结果第一条。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/knowledge/v1/eval")
public class MagEvalController {

    private final EvalMapper mapper;
    private final MagKnowledgeService knowledgeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // ---------- 用例 ----------

    @GetMapping("/cases")
    public R<List<Map<String, Object>>> cases(@RequestParam Long tenantId) {
        return R.ok(mapper.listCases(tenantId));
    }

    @PostMapping("/cases")
    public R<Map<String, Object>> createCase(@RequestBody CaseBody body) {
        if (body.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (body.getQuestion() == null || body.getQuestion().isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        if (body.getExpectedTitle() == null || body.getExpectedTitle().isBlank()) {
            throw new ServiceException("expectedTitle 不能为空");
        }
        mapper.insertCase(body.getTenantId(), body.getQuestion().trim(), body.getExpectedTitle().trim());
        return R.ok(Map.of("ok", true));
    }

    @DeleteMapping("/cases/{id}")
    public R<Map<String, Object>> deleteCase(@PathVariable long id, @RequestParam Long tenantId) {
        int n = mapper.deleteCase(tenantId, id);
        return R.ok(Map.of("deleted", n));
    }

    // ---------- 运行 ----------

    /** 运行评测：遍历租户用例 → top1 检索 → 标题精确匹配 → 命中率落库 */
    @PostMapping("/run")
    @SuppressWarnings("unchecked")
    public R<Map<String, Object>> run(@RequestBody RunBody body) {
        if (body.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        long tenantId = body.getTenantId();
        List<Map<String, Object>> cases = mapper.listCases(tenantId);
        if (cases.isEmpty()) {
            throw new ServiceException("评测用例为空，请先新增用例");
        }

        List<Map<String, Object>> detail = new ArrayList<>();
        int hits = 0;
        for (Map<String, Object> c : cases) {
            String question = String.valueOf(c.get("question"));
            String expected = String.valueOf(c.get("expectedTitle"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("question", question);
            item.put("expected", expected);
            try {
                Map<String, Object> result = knowledgeService.search(tenantId, question, 1);
                List<Map<String, Object>> resultHits =
                    (List<Map<String, Object>>) result.getOrDefault("hits", List.of());
                Map<String, Object> top1 = resultHits.isEmpty() ? null : resultHits.get(0);
                String actual = top1 == null ? "" : String.valueOf(top1.get("title"));
                double score = top1 == null ? 0d : ((Number) top1.getOrDefault("score", 0)).doubleValue();
                boolean hit = !actual.isBlank() && actual.equals(expected);
                if (hit) {
                    hits++;
                }
                item.put("actual", actual);
                item.put("score", score);
                item.put("hit", hit);
            } catch (Exception e) {
                log.warn("eval case fail q={}: {}", question, e.getMessage());
                item.put("actual", "");
                item.put("score", 0d);
                item.put("hit", false);
                item.put("error", e.getMessage());
            }
            detail.add(item);
        }

        int total = cases.size();
        BigDecimal hitRate = BigDecimal.valueOf((double) hits / total).setScale(4, RoundingMode.HALF_UP);
        String detailJson;
        try {
            detailJson = objectMapper.writeValueAsString(detail);
        } catch (Exception e) {
            detailJson = "[]";
        }
        long runId = mapper.insertRun(tenantId, total, hits, hitRate, detailJson);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", runId);
        vo.put("total", total);
        vo.put("top1Hits", hits);
        vo.put("hitRate", hitRate);
        vo.put("detail", detail);
        return R.ok(vo);
    }

    // ---------- 历史 ----------

    @GetMapping("/runs")
    public R<List<Map<String, Object>>> runs(@RequestParam Long tenantId) {
        return R.ok(mapper.listRuns(tenantId));
    }

    @GetMapping("/runs/{id}")
    public R<Map<String, Object>> runDetail(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(mapper.findRun(tenantId, id)
            .orElseThrow(() -> new ServiceException("评测记录不存在")));
    }

    @Data
    public static class CaseBody {
        private Long tenantId;
        private String question;
        private String expectedTitle;
    }

    @Data
    public static class RunBody {
        private Long tenantId;
    }
}
