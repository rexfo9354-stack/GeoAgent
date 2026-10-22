package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.system.domain.SysLoginInfo;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;


/**
 * 系统访问记录视图对象 sys_login_info
 *
 * @author Michelle.Chung
 * @date 2023-02-07
 */
@Data
@ExcelIgnoreUnannotated
public class SysLoginInfoVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 访问ID
     */
    @FesodExcelProperty(value = "序号")
    private Long infoId;

    /**
     * 用户账号
     */
    @FesodExcelProperty(value = "用户账号")
    private String userName;

    /**
     * 客户端
     */
    @FesodExcelProperty(value = "客户端")
    private String clientKey;

    /**
     * 设备类型
     */
    @FesodExcelProperty(value = "设备类型", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_device_type")
    private String deviceType;

    /**
     * 登录状态（0成功 1失败）
     */
    @FesodExcelProperty(value = "登录状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_common_status")
    private String status;

    /**
     * 登录IP地址
     */
    @FesodExcelProperty(value = "登录地址")
    private String ipaddr;

    /**
     * 登录地点
     */
    @FesodExcelProperty(value = "登录地点")
    private String loginLocation;

    /**
     * 浏览器类型
     */
    @FesodExcelProperty(value = "浏览器")
    private String browser;

    /**
     * 操作系统
     */
    @FesodExcelProperty(value = "操作系统")
    private String os;


    /**
     * 提示消息
     */
    @FesodExcelProperty(value = "提示消息")
    private String msg;

    /**
     * 访问时间
     */
    @FesodExcelProperty(value = "访问时间")
    private LocalDateTime loginTime;


}