package org.mag.spatial.infra;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

/**
 * PostGIS 空间查询（移植 ruoyi-mag 同名服务，SQL 逐字一致）。
 *
 * @author mag-v2
 */
@RequiredArgsConstructor
public class MagPostgisSpatialService {

    private final JdbcTemplate jdbc;

    public boolean intersectsWkt(String wktA, String wktB) {
        Integer n = jdbc.queryForObject(
            "SELECT COUNT(*) FROM (SELECT ST_GeomFromText(?, 4326) AS a, ST_GeomFromText(?, 4326) AS b) t WHERE ST_Intersects(t.a, t.b)",
            Integer.class, wktA, wktB);
        return n != null && n > 0;
    }

    public List<Map<String, Object>> listFeatures(int limit) {
        return jdbc.queryForList(
            "SELECT id, object_code, ST_AsGeoJSON(geom) AS geojson FROM mag_spatial_feature ORDER BY id DESC LIMIT ?",
            Math.min(Math.max(limit, 1), 500));
    }
}
