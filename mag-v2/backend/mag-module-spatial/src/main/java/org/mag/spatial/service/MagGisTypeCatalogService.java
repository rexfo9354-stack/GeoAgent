package org.mag.spatial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.spatial.entity.MagGisTypeDict;
import org.mag.spatial.mapper.MagGisTypeDictMapper;
import org.mag.spatial.vo.MagGisTypeCatalogVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GIS 类型目录（7 大类 / 50+ 种，含实例统计）。
 * 移植 ruoyi-mag MagGisTypeCatalogService，逻辑逐行一致。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGisTypeCatalogService {

    private final MagGisTypeDictMapper gisTypeDictMapper;

    public MagGisTypeCatalogVo loadCatalog(Long projectId) {
        List<MagGisTypeDict> rows = gisTypeDictMapper.selectList(new LambdaQueryWrapper<MagGisTypeDict>()
            .eq(MagGisTypeDict::getEnabled, 1)
            .orderByAsc(MagGisTypeDict::getCategory)
            .orderByAsc(MagGisTypeDict::getSortNo)
            .orderByAsc(MagGisTypeDict::getId));

        Map<String, Integer> instanceCounts = new LinkedHashMap<>();
        for (Map<String, Object> row : gisTypeDictMapper.countInstancesByObjType(projectId)) {
            Object objType = row.get("objType");
            Object cnt = row.get("cnt");
            if (objType != null && cnt != null) {
                instanceCounts.put(String.valueOf(objType), ((Number) cnt).intValue());
            }
        }

        Map<String, MagGisTypeCatalogVo.Category> categoryMap = new LinkedHashMap<>();
        List<String> restrictTypes = new ArrayList<>();
        int total = 0;
        int demo = 0;

        for (MagGisTypeDict row : rows) {
            MagGisTypeCatalogVo.Category cat = categoryMap.computeIfAbsent(row.getCategory(), k -> {
                MagGisTypeCatalogVo.Category c = new MagGisTypeCatalogVo.Category();
                c.setId(row.getCategory());
                c.setName(row.getCategoryCn());
                c.setIcon(row.getIcon());
                return c;
            });
            if (cat.getName() == null && row.getCategoryCn() != null) {
                cat.setName(row.getCategoryCn());
            }
            if (cat.getIcon() == null && row.getIcon() != null) {
                cat.setIcon(row.getIcon());
            }

            MagGisTypeCatalogVo.TypeItem item = new MagGisTypeCatalogVo.TypeItem();
            item.setObjType(row.getObjType());
            item.setLabel(row.getLabel());
            item.setGeom(row.getGeom());
            item.setDemo(row.getIsDemo() != null && row.getIsDemo() == 1);
            item.setColor(row.getColor());
            item.setInstanceCount(instanceCounts.getOrDefault(row.getObjType(), 0));
            cat.getTypes().add(item);

            total++;
            if (item.isDemo()) {
                demo++;
            }
            if (row.getIsRestrict() != null && row.getIsRestrict() == 1) {
                restrictTypes.add(row.getObjType());
            }
        }

        MagGisTypeCatalogVo vo = new MagGisTypeCatalogVo();
        vo.setCategories(categoryMap.size());
        vo.setTotal(total);
        vo.setDemo(demo);
        vo.setRestrictObjTypes(restrictTypes);
        vo.setCatalog(new ArrayList<>(categoryMap.values()));
        return vo;
    }
}
