package org.mag.system.api;

/**
 * 把 gis_type_dict 目录刷进 sys_dict（mag_gis_*）。
 * 写入方是身份模块；空间模块只发起调用，不持有 sys_dict Mapper。
 */
public interface GisSysDictSync {

    /**
     * 删除已有 mag_gis_* 字典后按 gis_type_dict 重写。
     *
     * @return 同步计数，字段与原空间域 SyncResult 一致
     */
    GisSysDictSyncResult replaceFromGisCatalog();
}
