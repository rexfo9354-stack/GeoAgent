package org.mag.system.api;

import lombok.Data;

/**
 * /mag/gis/types/sync-dict 的响应体。
 */
@Data
public class GisSysDictSyncResult {

    private int categories;
    private int dataRows;
    private int sourceRows;
}
