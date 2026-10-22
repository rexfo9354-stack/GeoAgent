package ${packageName}.domain.vo;

<#list importList as import>
import ${import};
</#list>
import ${packageName}.domain.${ClassName};
import org.mag.framework.excel.annotation.ExcelIgnoreUnannotated;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.annotation.ExcelDictFormat;
import org.mag.framework.excel.convert.ExcelDictConvert;
import org.mag.framework.translation.annotation.Translation;
import org.mag.framework.translation.constant.TransConstant;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * ${functionName}视图对象 ${tableName}
 *
 * @author ${author}
 * @date ${datetime}
 */
@Data
@ExcelIgnoreUnannotated
public class ${ClassName}Vo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

<#list columns as column>
<#if column.list>
    /**
     * ${column.columnComment}
     */
<#assign parentheseIndex = column.columnComment?index_of("（")>
<#if column.dictType?has_content>
    @FesodExcelProperty(value = "${column.columnLabel}", converter = ExcelDictConvert.class)
    @ExcelDictFormat(dictType = "${column.dictType}")
<#elseif parentheseIndex != -1>
    @FesodExcelProperty(value = "${column.columnLabel}", converter = ExcelDictConvert.class)
    @ExcelDictFormat(readConverterExp = "${column.readConverterExp()}")
<#else>
    @FesodExcelProperty(value = "${column.columnLabel}")
</#if>
    private ${column.javaType} ${column.javaField};

<#if column.htmlType == "imageUpload">
    /**
     * ${column.columnComment}Url
     */
    @Translation(type = TransConstant.OSS_ID_TO_URL, mapper = "${column.javaField}")
    private String ${column.javaField}Url;
</#if>
</#if>
</#list>

}