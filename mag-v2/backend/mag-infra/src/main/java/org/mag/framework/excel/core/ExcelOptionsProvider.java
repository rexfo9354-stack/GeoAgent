package org.mag.framework.excel.core;

import java.util.Set;

/**
 * Excel 下拉选项数据提供接口（对应旧系统 org.dromara.common.excel.core.ExcelOptionsProvider）。
 *
 * @author Angus
 */
public interface ExcelOptionsProvider {

    /**
     * 获取下拉选项数据。
     */
    Set<String> getOptions();

}
