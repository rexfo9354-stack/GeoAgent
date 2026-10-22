package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.system.domain.SysConfig;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;


/**
 * 参数配置视图对象 sys_config
 *
 * @author Michelle.Chung
 */
@Data
@ExcelIgnoreUnannotated
public class SysConfigVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 参数主键
     */
    @FesodExcelProperty(value = "参数主键")
    private Long configId;

    /**
     * 参数名称
     */
    @FesodExcelProperty(value = "参数名称")
    private String configName;

    /**
     * 参数键名
     */
    @FesodExcelProperty(value = "参数键名")
    private String configKey;

    /**
     * 参数键值
     */
    @FesodExcelProperty(value = "参数键值")
    private String configValue;

    /**
     * 系统内置（Y是 N否）
     */
    @FesodExcelProperty(value = "系统内置", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_yes_no")
    private String configType;

    /**
     * 备注
     */
    @FesodExcelProperty(value = "备注")
    private String remark;

    /**
     * 创建时间
     */
    @FesodExcelProperty(value = "创建时间")
    private LocalDateTime createTime;

}