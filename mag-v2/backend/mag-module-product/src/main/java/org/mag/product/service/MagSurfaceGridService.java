package org.mag.product.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.product.dto.SurfaceGridPayload;
import org.mag.product.entity.MagMapProduct;
import org.mag.product.mapper.MagMapProductMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Arrays;

/**
 * 磁图产品三维起伏面：{@code meta_json.surfaceGrid} 的校验与落库。
 *
 * <p>为什么放在产品域：三维色面/剖面要回答的是「这块区域的磁异常怎么分布」，
 * 属于产品数据资产，应由产品侧持久化，而不是每次由前端按轨迹点临时插值。
 * 网格可由算测数据生成（IDW + IGRF 参考场），也可回灌已有产品网格。</p>
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagSurfaceGridService {

    /** 单产品网格上限：250k 格 ≈ 2MB JSON，超出直接拒绝（前端 parseSurfaceGrid 同样有上限） */
    private static final int MAX_CELLS = 250_000;

    private final MagMapProductMapper mapProductMapper;
    private final ObjectMapper objectMapper;

    /** 写入并返回落库后的 surfaceGrid 节点 */
    public JsonNode save(Long productId, SurfaceGridPayload payload) {
        MagMapProduct product = mapProductMapper.selectById(productId);
        if (product == null) {
            throw new IllegalArgumentException("磁图产品不存在: " + productId);
        }
        ObjectNode grid = validateAndNormalize(payload);
        ObjectNode meta = readMeta(product.getMetaJson());
        meta.set("surfaceGrid", grid);
        meta.put("surfaceGridUpdatedAt", OffsetDateTime.now().toString());

        String json = meta.toString();
        mapProductMapper.update(null, new LambdaUpdateWrapper<MagMapProduct>()
            .eq(MagMapProduct::getId, productId)
            .set(MagMapProduct::getMetaJson, json));
        return grid;
    }

    /** 读取产品现有的 surfaceGrid；没有返回 null */
    public JsonNode read(Long productId) {
        MagMapProduct product = mapProductMapper.selectById(productId);
        if (product == null) {
            throw new IllegalArgumentException("磁图产品不存在: " + productId);
        }
        JsonNode meta = readMeta(product.getMetaJson());
        JsonNode grid = meta.get("surfaceGrid");
        return grid == null || grid.isNull() ? null : grid;
    }

    private ObjectNode readMeta(String metaJson) {
        if (StringUtils.isBlank(metaJson)) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(metaJson);
            if (node instanceof ObjectNode obj) {
                return obj;
            }
        } catch (Exception ignored) {
            // 旧数据 meta_json 非对象：重建，避免污染
        }
        return objectMapper.createObjectNode();
    }

    private ObjectNode validateAndNormalize(SurfaceGridPayload p) {
        if (p == null) {
            throw new IllegalArgumentException("surfaceGrid 载荷为空");
        }
        Integer cols = p.getCols();
        Integer rows = p.getRows();
        double[] values = p.getValues();
        if (cols == null || rows == null) {
            throw new IllegalArgumentException("cols/rows 必填");
        }
        if (cols < 2 || rows < 2 || cols > 1000 || rows > 1000) {
            throw new IllegalArgumentException("cols/rows 需在 2..1000");
        }
        long cells = (long) cols * rows;
        if (cells > MAX_CELLS) {
            throw new IllegalArgumentException("网格格数超限: " + cells + " > " + MAX_CELLS);
        }
        if (values == null || values.length != cells) {
            throw new IllegalArgumentException("values 长度必须等于 cols*rows=" + cells);
        }
        for (double v : values) {
            if (!Double.isFinite(v)) {
                throw new IllegalArgumentException("values 含非法值（NaN/Infinity）");
            }
        }
        Double cellM = p.getCellM();
        if (cellM == null || !(cellM > 0) || cellM > 100_000) {
            throw new IllegalArgumentException("cellM 需在 (0, 100000]");
        }
        Double lon = p.getOriginLon();
        Double lat = p.getOriginLat();
        if (lon == null || lat == null || Math.abs(lon) > 180 || Math.abs(lat) > 90) {
            throw new IllegalArgumentException("originLon/originLat 非法");
        }
        String field = StringUtils.isBlank(p.getField()) ? "deltaF" : p.getField().trim();
        if (!"deltaF".equals(field) && !"F".equals(field)) {
            throw new IllegalArgumentException("field 只支持 deltaF / F");
        }
        String origin = "sw".equalsIgnoreCase(p.getOrigin()) ? "sw" : "center";

        double[] sorted = values.clone();
        Arrays.sort(sorted);
        double vMin = p.getVMin() != null ? p.getVMin() : quantile(sorted, 0.05);
        double vMax = p.getVMax() != null ? p.getVMax() : quantile(sorted, 0.95);
        if (!(vMax > vMin)) {
            vMax = vMin + 1;
        }

        ObjectNode node = objectMapper.createObjectNode();
        node.put("originLon", lon);
        node.put("originLat", lat);
        node.put("origin", origin);
        node.put("cols", cols);
        node.put("rows", rows);
        node.put("cellM", cellM);
        node.put("field", field);
        node.put("unit", StringUtils.isBlank(p.getUnit()) ? "nT" : p.getUnit().trim());
        node.put("crs", StringUtils.isBlank(p.getCrs()) ? "EPSG:4326" : p.getCrs().trim());
        node.put("rampId", StringUtils.isBlank(p.getRampId())
            ? ("deltaF".equals(field) ? "delta-surface" : "alt-surface") : p.getRampId().trim());
        node.put("vMin", round(vMin));
        node.put("vMax", round(vMax));
        node.put("zScale", p.getZScale() != null ? p.getZScale() : 80.0);
        if (StringUtils.isNotBlank(p.getMagFrame())) {
            node.put("magFrame", p.getMagFrame());
        }
        ArrayNode arr = node.putArray("values");
        for (double v : values) {
            arr.add(round(v));
        }
        if (StringUtils.isNotBlank(p.getDeviceSn())) {
            node.put("deviceSn", p.getDeviceSn());
        }
        if (StringUtils.isNotBlank(p.getWindowStart())) {
            node.put("windowStart", p.getWindowStart());
        }
        if (StringUtils.isNotBlank(p.getWindowEnd())) {
            node.put("windowEnd", p.getWindowEnd());
        }
        if (p.getFrameCount() != null) {
            node.put("frameCount", p.getFrameCount());
        }
        node.put("algorithm", StringUtils.isBlank(p.getAlgorithm()) ? "idw+igrf" : p.getAlgorithm());
        return node;
    }

    private static double quantile(double[] sorted, double q) {
        if (sorted.length == 0) {
            return 0;
        }
        double pos = (sorted.length - 1) * q;
        int lo = (int) Math.floor(pos);
        int hi = (int) Math.ceil(pos);
        if (lo == hi) {
            return sorted[lo];
        }
        double f = pos - lo;
        return sorted[lo] * (1 - f) + sorted[hi] * f;
    }

    /** 落库保留 2 位小数，nT 量级足够，体积减半 */
    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
