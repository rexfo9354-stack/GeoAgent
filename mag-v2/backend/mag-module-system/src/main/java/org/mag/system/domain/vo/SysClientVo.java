package org.mag.system.domain.vo;

import lombok.Data;
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.system.domain.SysClient;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;


/**
 * 授权管理视图对象 sys_client
 *
 * @author Michelle.Chung
 * @date 2023-05-15
 */
@Data
@ExcelIgnoreUnannotated
public class SysClientVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * id
     */
    @FesodExcelProperty(value = "id")
    private Long id;

    /**
     * 客户端id
     */
    @FesodExcelProperty(value = "客户端id")
    private String clientId;

    /**
     * 客户端key
     */
    @FesodExcelProperty(value = "客户端key")
    private String clientKey;

    /**
     * 客户端秘钥
     */
    @FesodExcelProperty(value = "客户端秘钥")
    private String clientSecret;

    /**
     * 授权类型
     */
    private List<String> grantTypeList;

    /**
     * 授权类型
     */
    @FesodExcelProperty(value = "授权类型")
    private String grantType;

    /**
     * 设备类型
     */
    private String deviceType;

    /**
     * 允许访问路径
     */
    @FesodExcelProperty(value = "允许访问路径")
    private String accessPath;

    /**
     * 允许访问路径列表
     */
    private List<String> accessPathList;

    /**
     * IP白名单
     */
    @FesodExcelProperty(value = "IP白名单")
    private String ipWhitelist;

    /**
     * IP白名单列表
     */
    private List<String> ipWhitelistList;

    /**
     * token活跃超时时间
     */
    @FesodExcelProperty(value = "token活跃超时时间")
    private Long activeTimeout;

    /**
     * token固定超时时间
     */
    @FesodExcelProperty(value = "token固定超时时间")
    private Long timeout;

    /**
     * 状态（0正常 1停用）
     */
    @FesodExcelProperty(value = "状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(readConverterExp = "0=正常,1=停用")
    private String status;


}