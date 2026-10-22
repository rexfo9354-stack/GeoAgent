package org.mag.framework.excel.core;

import java.util.List;

/**
 * excel 返回对象（对应旧系统 org.dromara.common.excel.core.ExcelResult）。
 *
 * @author Lion Li
 */
public interface ExcelResult<T> {

    /**
     * 对象列表
     */
    List<T> getList();

    /**
     * 错误列表
     */
    List<String> getErrorList();

    /**
     * 导入回执
     */
    String getAnalysis();
}
