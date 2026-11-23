package org.mag.spatial.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.spatial.entity.MagCoverageCell;
import org.mag.spatial.entity.MagNavResult;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.spatial.mapper.MagCoverageCellMapper;
import org.mag.spatial.mapper.MagNavResultMapper;
import org.mag.spatial.mapper.MagSpatialObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MagSpatialQueryServiceImpl implements MagSpatialQueryService {

    private final MagSpatialObjectMapper spatialObjectMapper;
    private final MagCoverageCellMapper coverageCellMapper;
    private final MagNavResultMapper navResultMapper;

    @Override
    public List<MagSpatialObject> listRecent(int limit) {
        return spatialObjectMapper.selectList(new LambdaQueryWrapper<MagSpatialObject>()
            .orderByDesc(MagSpatialObject::getId)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagSpatialObject> listActiveByProject(Long projectId, int limit) {
        LambdaQueryWrapper<MagSpatialObject> q = new LambdaQueryWrapper<MagSpatialObject>()
            .ne(MagSpatialObject::getStatus, "deleted")
            .orderByAsc(MagSpatialObject::getObjType)
            .last("LIMIT " + clamp(limit, 1, 2000));
        if (projectId != null) {
            q.eq(MagSpatialObject::getProjectId, projectId);
        }
        return spatialObjectMapper.selectList(q);
    }

    @Override
    public Optional<MagSpatialObject> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(spatialObjectMapper.selectById(id));
    }

    @Override
    public List<MagSpatialObject> search(String keyword, int limit) {
        int lim = clamp(limit, 1, 50);
        LambdaQueryWrapper<MagSpatialObject> q = new LambdaQueryWrapper<MagSpatialObject>()
            .ne(MagSpatialObject::getStatus, "deleted")
            .orderByDesc(MagSpatialObject::getId)
            .last("LIMIT " + lim);
        String kw = keyword == null ? "" : keyword.trim();
        if (!kw.isEmpty()) {
            String alias = aliasType(kw);
            q.and(w -> {
                w.like(MagSpatialObject::getName, kw)
                    .or().like(MagSpatialObject::getCode, kw)
                    .or().like(MagSpatialObject::getObjType, kw)
                    .or().like(MagSpatialObject::getDescription, kw);
                if (alias != null) {
                    w.or().eq(MagSpatialObject::getObjType, alias);
                }
            });
        }
        return spatialObjectMapper.selectList(q);
    }

    private static String aliasType(String keyword) {
        if (keyword.contains("禁飞")) {
            return "restricted_zone";
        }
        if (keyword.contains("航线") || keyword.contains("航路")) {
            return "operation_route";
        }
        if (keyword.contains("走廊")) {
            return "airway_corridor";
        }
        if (keyword.contains("可飞")) {
            return "flyable_zone";
        }
        return null;
    }

    @Override
    public List<MagCoverageCell> listCoverageCells(int limit) {
        return coverageCellMapper.selectList(new LambdaQueryWrapper<MagCoverageCell>()
            .orderByAsc(MagCoverageCell::getMagMapId)
            .orderByAsc(MagCoverageCell::getCellX)
            .orderByAsc(MagCoverageCell::getCellY)
            .last("LIMIT " + clamp(limit, 1, 10_000)));
    }

    @Override
    public List<MagCoverageCell> listCoverageCellsByMapIds(Collection<Long> magMapIds) {
        if (magMapIds == null || magMapIds.isEmpty()) {
            return List.of();
        }
        return coverageCellMapper.selectList(new LambdaQueryWrapper<MagCoverageCell>()
            .in(MagCoverageCell::getMagMapId, magMapIds)
            .orderByAsc(MagCoverageCell::getMagMapId)
            .orderByAsc(MagCoverageCell::getCellX)
            .orderByAsc(MagCoverageCell::getCellY));
    }

    @Override
    public long countNavByTaskId(Long taskId) {
        if (taskId == null) {
            return 0L;
        }
        return navResultMapper.selectCount(new LambdaQueryWrapper<MagNavResult>()
            .eq(MagNavResult::getTaskId, taskId));
    }

    @Override
    public List<MagNavResult> listNavByTask(Long taskId, LocalDateTime from, LocalDateTime to, int limit) {
        LambdaQueryWrapper<MagNavResult> qw = new LambdaQueryWrapper<MagNavResult>()
            .eq(MagNavResult::getTaskId, taskId)
            .orderByAsc(MagNavResult::getTs);
        if (from != null) {
            qw.ge(MagNavResult::getTs, from);
        }
        if (to != null) {
            qw.le(MagNavResult::getTs, to);
        }
        qw.last("LIMIT " + clamp(limit, 1, 2000));
        return navResultMapper.selectList(qw);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }

    @Override
    public List<Map<String, Object>> listNavTaskStats() {
        return navResultMapper.selectTaskNavStats();
    }
}
