package org.mag.stream.api;

import org.mag.stream.domain.entity.MagTransferJob;

import java.util.List;

/**
 * 遥测/传输域对外查询门面。
 */
public interface MagStreamQueryService {

    List<MagTransferJob> listTransferJobsRecent(int limit);
}
