package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.system.domain.SysDictType;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;


/**
 * 字典类型视图对象 sys_dict_type
 *
 * @author Michelle.Chung
 */
@Data
@ExcelIgnoreUnannotated
public class SysDictTypeVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 字典主键
     */
    @FesodExcelProperty(value = "字典主键")
    private Long dictId;

    /**
     * 字典名称
     */
    @FesodExcelProperty(value = "字典名称")
    private String dictName;

    /**
     * 字典类型
     */
    @FesodExcelProperty(value = "字典类型")
    private String dictType;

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