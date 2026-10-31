package org.mag.spatial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.spatial.infra.MagGeoServerReloadService;
import org.mag.spatial.infra.MagPostgisSyncService;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.spatial.entity.MagSpatialObjectAudit;
import org.mag.spatial.mapper.MagSpatialObjectAuditMapper;
import org.mag.spatial.mapper.MagSpatialObjectMapper;
import org.mag.domain.page.PageQuery;
import org.mag.spatial.vo.MagGisBootstrapVo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 空间对象域（移植 ruoyi-mag MagController 空间段 + MagSpatialController 导入导出段，
 * 逻辑逐行一致；PostGIS 同步复用本模块已回植的 org.mag.biz.infra 实现）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagSpatialService {

    private final MagSpatialObjectMapper spatialObjectMapper;
    private final MagSpatialObjectAuditMapper spatialObjectAuditMapper;
    private final MagGisTreeService gisTreeService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<MagPostgisSyncService> postgisSyncService;
    private final MagGeoServerReloadService geoServerReloadService;

    // ---------- 契约 CRUD（/mag/spatial） ----------

    public PageResult<MagSpatialObject> list(MagSpatialObject query, PageQuery pageQuery) {
        Page<MagSpatialObject> page = pageQuery.build();
        spatialObjectMapper.selectPage(page, spatialCondition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagSpatialObject info(Long id) {
        return spatialObjectMapper.selectById(id);
    }

    public List<MagSpatialObjectAudit> audits(Long id) {
        return spatialObjectAuditMapper.selectList(new LambdaQueryWrapper<MagSpatialObjectAudit>()
            .eq(MagSpatialObjectAudit::getObjId, id)
            .orderByDesc(MagSpatialObjectAudit::getVersion)
            .last("LIMIT 50"));
    }

    /**
     * @return 新建实体；插入失败抛异常交由全局处理器
     */
    public MagSpatialObject add(MagSpatialObject bo) {
        if (bo.getVersion() == null) {
            bo.setVersion(1);
        }
        if (StringUtils.isBlank(bo.getStatus())) {
            bo.setStatus("active");
        }
        bo.setCreatedAt(LocalDateTime.now());
        bo.setUpdatedAt(LocalDateTime.now());
        spatialObjectMapper.insert(bo);
        writeSpatialAudit(bo.getId(), bo.getObjType(), "create", bo.getVersion(), null, bo, bo.getCreatedBy());
        return bo;
    }

    /**
     * @return 更新后的实体；id 不存在返回 null（由控制器回 R.fail）
     */
    public MagSpatialObject edit(MagSpatialObject bo) {
        MagSpatialObject old = spatialObjectMapper.selectById(bo.getId());
        if (old == null) {
            return null;
        }
        int nextVer = (old.getVersion() != null ? old.getVersion() : 0) + 1;
        bo.setVersion(nextVer);
        bo.setUpdatedAt(LocalDateTime.now());
        spatialObjectMapper.updateById(bo);
        writeSpatialAudit(bo.getId(), bo.getObjType(), "update", nextVer, old, bo, bo.getUpdatedBy());
        return bo;
    }

    /** 软删除（status=deleted + 审计） */
    public void remove(Long[] ids) {
        for (Long id : ids) {
            MagSpatialObject old = spatialObjectMapper.selectById(id);
            if (old == null) {
                continue;
            }
            old.setStatus("deleted");
            old.setUpdatedAt(LocalDateTime.now());
            spatialObjectMapper.updateById(old);
            writeSpatialAudit(id, old.getObjType(), "delete", old.getVersion(), old, null, old.getUpdatedBy());
        }
    }

    /** 隐藏图层（软删除，保留审计） */
    public boolean hide(Long id) {
        MagSpatialObject old = spatialObjectMapper.selectById(id);
        if (old == null) {
            return false;
        }
        old.setStatus("hidden");
        old.setUpdatedAt(LocalDateTime.now());
        spatialObjectMapper.updateById(old);
        writeSpatialAudit(id, old.getObjType(), "update", old.getVersion(), old, old, old.getUpdatedBy());
        return true;
    }

    // ---------- GIS 页 bootstrap ----------

    /** GIS 页一次性加载：空间对象列表 + 行政区划树（旧 MagController.gisBootstrap） */
    public MagGisBootstrapVo gisBootstrap() {
        MagGisBootstrapVo vo = new MagGisBootstrapVo();
        vo.setSpatials(spatialObjectMapper.selectList(new LambdaQueryWrapper<MagSpatialObject>()
            .ne(MagSpatialObject::getStatus, "deleted")
            .orderByAsc(MagSpatialObject::getProjectId)
            .orderByAsc(MagSpatialObject::getObjType)
            .last("LIMIT 500")));
        vo.setHierarchy(gisTreeService.buildBootstrapSeed());
        return vo;
    }

    // ---------- 导入 / 导出（旧 MagSpatialController） ----------

    public Map<String, Object> importFeatures(Map<String, Object> body) {
        List<?> features = extractFeatures(body);
        int imported = 0;
        List<Long> ids = new ArrayList<>();
        for (Object raw : features) {
            if (!(raw instanceof Map<?, ?> feature)) {
                continue;
            }
            MagSpatialObject bo = mapFeature(feature);
            if (bo == null) {
                continue;
            }
            if (bo.getVersion() == null) {
                bo.setVersion(1);
            }
            if (StringUtils.isBlank(bo.getStatus())) {
                bo.setStatus("active");
            }
            bo.setCreatedAt(LocalDateTime.now());
            bo.setUpdatedAt(LocalDateTime.now());
            spatialObjectMapper.insert(bo);
            ids.add(bo.getId());
            imported++;
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("imported", imported);
        vo.put("ids", ids);
        MagPostgisSyncService sync = postgisSyncService.getIfAvailable();
        if (sync != null && imported > 0) {
            vo.put("postgisSpatialSynced", sync.syncSpatialObjects());
            geoServerReloadService.reload();
        }
        return vo;
    }

    public Map<String, Object> export(Long projectId, String objType) {
        LambdaQueryWrapper<MagSpatialObject> q = new LambdaQueryWrapper<MagSpatialObject>()
            .ne(MagSpatialObject::getStatus, "deleted")
            .orderByAsc(MagSpatialObject::getId);
        if (projectId != null) {
            q.eq(MagSpatialObject::getProjectId, projectId);
        }
        if (StringUtils.isNotBlank(objType)) {
            q.eq(MagSpatialObject::getObjType, objType);
        }
        List<MagSpatialObject> rows = spatialObjectMapper.selectList(q);
        List<Map<String, Object>> features = new ArrayList<>();
        for (MagSpatialObject row : rows) {
            Map<String, Object> feature = new LinkedHashMap<>();
            feature.put("type", "Feature");
            @SuppressWarnings("unchecked")
            Map<String, Object> props = objectMapper.convertValue(row, Map.class);
            props.remove("geometry");
            feature.put("properties", props);
            if (StringUtils.isNotBlank(row.getGeometry())) {
                try {
                    feature.put("geometry", objectMapper.readValue(row.getGeometry(), Map.class));
                } catch (Exception ignored) {
                    feature.put("geometry", null);
                }
            }
            features.add(feature);
        }
        Map<String, Object> fc = new LinkedHashMap<>();
        fc.put("type", "FeatureCollection");
        fc.put("features", features);
        fc.put("count", features.size());
        return fc;
    }

    // ---------- 内部 ----------

    private LambdaQueryWrapper<MagSpatialObject> spatialCondition(MagSpatialObject q) {
        return new LambdaQueryWrapper<MagSpatialObject>()
            .eq(StringUtils.isNotBlank(q.getObjType()), MagSpatialObject::getObjType, q.getObjType())
            .eq(q.getProjectId() != null, MagSpatialObject::getProjectId, q.getProjectId())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagSpatialObject::getStatus, q.getStatus())
            .like(StringUtils.isNotBlank(q.getName()), MagSpatialObject::getName, q.getName())
            .orderByDesc(MagSpatialObject::getUpdatedAt);
    }

    private void writeSpatialAudit(Long objId, String objType, String action, Integer version,
                                   MagSpatialObject oldBo, MagSpatialObject newBo, String operator) {
        try {
            MagSpatialObjectAudit audit = new MagSpatialObjectAudit();
            audit.setObjId(objId);
            audit.setObjType(objType);
            audit.setAction(action);
            audit.setVersion(version != null ? version : 1);
            audit.setOperator(operator);
            audit.setCreatedAt(LocalDateTime.now());
            if (oldBo != null) {
                audit.setOldSnapshot(objectMapper.writeValueAsString(oldBo));
            }
            if (newBo != null) {
                audit.setNewSnapshot(objectMapper.writeValueAsString(newBo));
            }
            spatialObjectAuditMapper.insert(audit);
        } catch (Exception ignored) {
            /* 审计写入失败不阻断主流程 */
        }
    }

    @SuppressWarnings("unchecked")
    private List<?> extractFeatures(Map<String, Object> body) {
        if (body == null) {
            return List.of();
        }
        Object features = body.get("features");
        if (features instanceof List<?> list) {
            return list;
        }
        Object objects = body.get("objects");
        if (objects instanceof List<?> list) {
            return list;
        }
        if (body.containsKey("objType") || body.containsKey("geometry")) {
            return List.of(body);
        }
        return List.of();
    }

    @SuppressWarnings("unchecked")
    private MagSpatialObject mapFeature(Map<?, ?> feature) {
        Object props = feature.get("properties");
        Map<String, Object> source = props instanceof Map<?, ?> pm
            ? (Map<String, Object>) pm
            : (Map<String, Object>) feature;
        if (source == null || source.isEmpty()) {
            return null;
        }
        MagSpatialObject bo = objectMapper.convertValue(source, MagSpatialObject.class);
        Object geometry = feature.get("geometry");
        if (geometry != null) {
            try {
                bo.setGeometry(objectMapper.writeValueAsString(geometry));
            } catch (Exception ignored) {
                /* keep existing geometry */
            }
        } else if (source.get("geometry") != null) {
            try {
                bo.setGeometry(objectMapper.writeValueAsString(source.get("geometry")));
            } catch (Exception ignored) {
                /* noop */
            }
        }
        bo.setId(null);
        return bo;
    }
}
