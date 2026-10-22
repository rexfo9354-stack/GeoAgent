package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.system.domain.SysDictData;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;


/**
 * 字典数据视图对象 sys_dict_data
 *
 * @author Michelle.Chung
 */
@Data
@ExcelIgnoreUnannotated
public class SysDictDataVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 字典编码
     */
    @FesodExcelProperty(value = "字典编码")
    private Long dictCode;

    /**
     * 字典排序
     */
    @FesodExcelProperty(value = "字典排序")
    private Integer dictSort;

    /**
     * 字典标签
     */
    @FesodExcelProperty(value = "字典标签")
    private String dictLabel;

    /**
     * 字典键值
     */
    @FesodExcelProperty(value = "字典键值")
    private String dictValue;

    /**
     * 字典类型
     */
    @FesodExcelProperty(value = "字典类型")
    private String dictType;

    /**
     * 样式属性（其他样式扩展）
     */
    private String cssClass;

    /**
     * 表格回显样式
     */
    private String listClass;

    /**
     * 是否默认（Y是 N否）
     */
    @FesodExcelProperty(value = "是否默认", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_yes_no")
    private String isDefault;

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