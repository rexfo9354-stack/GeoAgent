package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.system.domain.SysOperLog;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;


/**
 * 操作日志记录视图对象 sys_oper_log
 *
 * @author Michelle.Chung
 * @date 2023-02-07
 */
@Data
@ExcelIgnoreUnannotated
public class SysOperLogVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 日志主键
     */
    @FesodExcelProperty(value = "日志主键")
    private Long operId;

    /**
     * 模块标题
     */
    @FesodExcelProperty(value = "操作模块")
    private String title;

    /**
     * 业务类型（0其它 1新增 2修改 3删除）
     */
    @FesodExcelProperty(value = "业务类型", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_oper_type")
    private Integer businessType;

    /**
     * 业务类型数组
     */
    private Integer[] businessTypes;

    /**
     * 方法名称
     */
    @FesodExcelProperty(value = "请求方法")
    private String method;

    /**
     * 请求方式
     */
    @FesodExcelProperty(value = "请求方式")
    private String requestMethod;

    /**
     * 操作类别（0其它 1后台用户 2手机端用户）
     */
    @FesodExcelProperty(value = "操作类别", converter = ExcelDictConvert.class)
    @ExcelDictFormat(readConverterExp = "0=其它,1=后台用户,2=手机端用户")
    private Integer operatorType;

    /**
     * 操作人员
     */
    @FesodExcelProperty(value = "操作人员")
    private String operName;

    /**
     * 操作用户ID
     */
    @FesodExcelProperty(value = "操作用户ID")
    private Long userId;

    /**
     * 操作部门ID
     */
    @FesodExcelProperty(value = "操作部门ID")
    private Long deptId;

    /**
     * 部门名称
     */
    @FesodExcelProperty(value = "部门名称")
    private String deptName;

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
     * 请求URL
     */
    @FesodExcelProperty(value = "请求地址")
    private String operUrl;

    /**
     * 主机地址
     */
    @FesodExcelProperty(value = "操作地址")
    private String operIp;

    /**
     * 操作地点
     */
    @FesodExcelProperty(value = "操作地点")
    private String operLocation;

    /**
     * 请求参数
     */
    @FesodExcelProperty(value = "请求参数")
    private String operParam;

    /**
     * 返回参数
     */
    @FesodExcelProperty(value = "返回参数")
    private String jsonResult;

    /**
     * 操作状态（0正常 1异常）
     */
    @FesodExcelProperty(value = "状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "sys_common_status")
    private Integer status;

    /**
     * 错误消息
     */
    @FesodExcelProperty(value = "错误消息")
    private String errorMsg;

    /**
     * 操作时间
     */
    @FesodExcelProperty(value = "操作时间")
    private LocalDateTime operTime;

    /**
     * 消耗时间
     */
    @FesodExcelProperty(value = "消耗时间")
    private Long costTime;
}