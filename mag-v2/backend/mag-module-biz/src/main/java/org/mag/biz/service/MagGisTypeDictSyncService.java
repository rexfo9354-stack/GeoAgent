package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.domain.entity.MagGisTypeDict;
import org.mag.domain.mapper.MagGisTypeDictMapper;
import org.mag.domain.mapper.MagSysDictSyncMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 将 gis_type_dict 同步到 sys_dict，供 /system/dict 管理页展示。
 * 移植 ruoyi-mag MagGisTypeDictSyncService.syncToSysDict，逻辑逐行一致
 * （旧类中 upsertOne 为无调用方的死代码预留项，未移植）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagGisTypeDictSyncService {

    private static final int CATEGORY_COUNT = 7;

    private final MagGisTypeDictMapper gisTypeDictMapper;
    private final MagSysDictSyncMapper sysDictSyncMapper;

    @Transactional(rollbackFor = Exception.class)
    public SyncResult syncToSysDict() {
        List<MagGisTypeDict> rows = gisTypeDictMapper.selectList(new LambdaQueryWrapper<MagGisTypeDict>()
            .eq(MagGisTypeDict::getEnabled, 1)
            .orderByAsc(MagGisTypeDict::getCategory)
            .orderByAsc(MagGisTypeDict::getSortNo)
            .orderByAsc(MagGisTypeDict::getId));
        if (rows.isEmpty()) {
            throw new IllegalStateException("gis_type_dict 无数据，请先执行 sql/patch-gis-type-sys-dict.sql");
        }

        sysDictSyncMapper.deleteGisDictData();
        sysDictSyncMapper.deleteGisDictTypes();
        sysDictSyncMapper.insertGisDictTypes();
        int dataRows = sysDictSyncMapper.insertGisDictDataFromCatalog();

        SyncResult result = new SyncResult();
        result.setCategories(CATEGORY_COUNT);
        result.setDataRows(dataRows);
        result.setSourceRows(rows.size());
        return result;
    }

    @Data
    public static class SyncResult {
        private int categories;
        private int dataRows;
        private int sourceRows;
    }
}
