package org.mag.framework.excel.core;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.event.AnalysisEventListener;
import org.apache.fesod.sheet.exception.ExcelAnalysisException;
import org.apache.fesod.sheet.exception.ExcelDataConvertException;
import org.mag.framework.core.utils.StreamUtils;
import org.mag.framework.core.utils.ValidatorUtils;
import org.mag.framework.json.utils.JsonUtils;

import java.util.Map;
import java.util.Set;

/**
 * Excel 导入监听（对应旧系统 org.dromara.common.excel.core.DefaultExcelListener）。
 *
 * @author Yjoioooo
 * @author Lion Li
 */
@Slf4j
@NoArgsConstructor
public class DefaultExcelListener<T> extends AnalysisEventListener<T> implements ExcelListener<T> {

    private Boolean isValidate = Boolean.TRUE;

    private Map<Integer, String> headMap;

    private final ExcelResult<T> excelResult = new DefaultExcelResult<>();

    private Boolean failFast = Boolean.TRUE;

    public DefaultExcelListener(boolean isValidate) {
        this.isValidate = isValidate;
    }

    public DefaultExcelListener(boolean isValidate, boolean failFast) {
        this.isValidate = isValidate;
        this.failFast = failFast;
    }

    @Override
    public void onException(Exception exception, AnalysisContext context) throws Exception {
        String errMsg = null;
        if (exception instanceof ExcelDataConvertException excelDataConvertException) {
            Integer rowIndex = excelDataConvertException.getRowIndex();
            Integer columnIndex = excelDataConvertException.getColumnIndex();
            errMsg = StrUtil.format("第{}行-第{}列-表头{}: 解析异常<br/>",
                rowIndex + 1, columnIndex + 1, headMap == null ? "" : headMap.get(columnIndex));
            if (log.isDebugEnabled()) {
                log.warn(errMsg);
            }
        }
        if (exception instanceof ConstraintViolationException constraintViolationException) {
            Set<ConstraintViolation<?>> constraintViolations = constraintViolationException.getConstraintViolations();
            String constraintViolationsMsg = StreamUtils.join(constraintViolations, ConstraintViolation::getMessage, ", ");
            errMsg = StrUtil.format("第{}行数据校验异常: {}", context.readRowHolder().getRowIndex() + 1, constraintViolationsMsg);
            if (log.isDebugEnabled()) {
                log.warn(errMsg);
            }
        }
        if (errMsg == null) {
            errMsg = StrUtil.format("第{}行数据异常: {}", context.readRowHolder().getRowIndex() + 1, exception.getMessage());
            log.warn(errMsg, exception);
        }
        excelResult.getErrorList().add(errMsg);
        if (failFast) {
            throw new ExcelAnalysisException(errMsg);
        }
    }

    @Override
    public void invokeHeadMap(Map<Integer, String> headMap, AnalysisContext context) {
        this.headMap = headMap;
        log.debug("解析到一条表头数据: {}", JsonUtils.toJsonString(headMap));
    }

    @Override
    public void invoke(T data, AnalysisContext context) {
        if (isValidate) {
            ValidatorUtils.validate(data);
        }
        excelResult.getList().add(data);
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        log.debug("所有数据解析完成！");
    }

    @Override
    public ExcelResult<T> getExcelResult() {
        return excelResult;
    }

}
