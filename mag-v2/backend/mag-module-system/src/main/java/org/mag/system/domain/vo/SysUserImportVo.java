package org.mag.system.domain.vo;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户对象导入VO
 *
 * @author Lion Li
 */

@Data
@NoArgsConstructor
// @Accessors(chain = true) // 导入不允许使用 会找不到set方法
public class SysUserImportVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 用户ID
     */
    @FesodExcelProperty(value = "用户序号")
    private Long userId;

    /**
     * 部门ID
     */
    @FesodExcelProperty(value = "部门名称")
    private Long deptId;

    /**
     * 用户账号
     */
    @FesodExcelProperty(value = "用户账号")
    private String userName;

    /**
     * 用户昵称
     */
    @FesodExcelProperty(value = "用户昵称")
    private String nickName;

    /**
     * 用户邮箱
     */
    @FesodExcelProperty(value = "用户邮箱")
    private String email;

    /**
     * 手机号码
     */
    @FesodExcelProperty(value = "手机号码")
    private String phoneNumber;

    /**
     * 用户性别（0男 1女 2未知）
     */
    @FesodExcelProperty(value = "用户性别", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_user_gender")
    private String gender;

    /**
     * 账号状态（0正常 1停用）
     */
    @FesodExcelProperty(value = "账号状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_normal_disable")
    private String status;

}