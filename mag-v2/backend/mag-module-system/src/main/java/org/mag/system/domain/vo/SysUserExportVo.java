package org.mag.system.domain.vo;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户对象导出VO
 *
 * @author Lion Li
 */
@Data
@NoArgsConstructor
public class SysUserExportVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 用户ID
     */
    @FesodExcelProperty(value = "用户序号")
    private Long userId;

    /**
     * 用户账号
     */
    @FesodExcelProperty(value = "用户账号")
    private String userName;

    /**
     * 部门ID
     */
    @FesodExcelProperty(value = "部门名称")
    private Long deptId;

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

    /**
     * 最后登录IP
     */
    @FesodExcelProperty(value = "最后登录IP")
    private String loginIp;

    /**
     * 最后登录时间
     */
    @FesodExcelProperty(value = "最后登录时间")
    private LocalDateTime loginDate;

    /**
     * 负责人
     */
    @FesodExcelProperty(value = "部门负责人")
    private String leaderName;

}