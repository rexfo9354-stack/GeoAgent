package org.mag.framework.excel.core;

import org.apache.fesod.sheet.read.listener.ReadListener;

/**
 * Excel 导入监听（对应旧系统 org.dromara.common.excel.core.ExcelListener）。
 *
 * @author Lion Li
 */
public interface ExcelListener<T> extends ReadListener<T> {

    /**
     * 获取 Excel 导入结果。
     */
    ExcelResult<T> getExcelResult();

}
