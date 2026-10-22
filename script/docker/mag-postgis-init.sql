CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE IF NOT EXISTS mag_spatial_feature (
    id          BIGSERIAL PRIMARY KEY,
    tenant_id   BIGINT DEFAULT 1,
    object_code VARCHAR(64) NOT NULL,
    geom        GEOMETRY(Geometry, 4326),
    props       JSONB,
    updated_at  TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mag_spatial_geom ON mag_spatial_feature USING GIST (geom);

-- 磁图覆盖格 / GNSS 轨迹（由 MySQL ry-vue 同步，供 GeoServer PostGIS 图层发布）
CREATE TABLE IF NOT EXISTS mag_coverage (
    id          BIGSERIAL PRIMARY KEY,
    cell_x      INT,
    cell_y      INT,
    covered     SMALLINT,
    sigma_nT    DOUBLE PRECISION,
    mag_map_id  BIGINT,
    geom        GEOMETRY(Polygon, 4326)
);

CREATE TABLE IF NOT EXISTS mag_track (
    id          BIGSERIAL PRIMARY KEY,
    device_id   VARCHAR(64),
    ts          BIGINT,
    heading     DOUBLE PRECISION,
    geom        GEOMETRY(Point, 4326)
);

CREATE INDEX IF NOT EXISTS idx_mag_coverage_geom ON mag_coverage USING GIST (geom);
CREATE INDEX IF NOT EXISTS idx_mag_track_geom ON mag_track USING GIST (geom);
