package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.framework.translation.annotation.Translation;
import org.mag.framework.translation.constant.TransConstant;
import org.mag.system.domain.SysPost;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 岗位信息视图对象 sys_post
 *
 * @author Michelle.Chung
 */
@Data
@ExcelIgnoreUnannotated
public class SysPostVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 岗位ID
     */
    @FesodExcelProperty(value = "岗位序号")
    private Long postId;

    /**
     * 部门id
     */
    @FesodExcelProperty(value = "部门id")
    private Long deptId;

    /**
     * 岗位编码
     */
    @FesodExcelProperty(value = "岗位编码")
    private String postCode;

    /**
     * 岗位名称
     */
    @FesodExcelProperty(value = "岗位名称")
    private String postName;

    /**
     * 岗位类别编码
     */
    @FesodExcelProperty(value = "类别编码")
    private String postCategory;

    /**
     * 显示顺序
     */
    @FesodExcelProperty(value = "岗位排序")
    private Integer postSort;

    /**
     * 状态（0正常 1停用）
     */
    @FesodExcelProperty(value = "状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_normal_disable")
    private String status;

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

    /**
     * 部门名
     */
    @Translation(type = TransConstant.DEPT_ID_TO_NAME, mapper = "deptId")
    private String deptName;

}