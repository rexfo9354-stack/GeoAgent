package org.mag.system.api;

import org.mag.system.api.domain.OssDTO;

import java.util.List;

/**
 * 通用 OSS服务（契约不变）
 *
 * @author Lion Li
 */
public interface OssService {

    /**
     * 通过ossId查询对应的url
     *
     * @param ossIds ossId串逗号分隔
     * @return url串逗号分隔
     */
    String selectUrlByIds(String ossIds);

    /**
     * 通过ossId查询列表
     */
    List<OssDTO> selectByIds(String ossIds);
}
