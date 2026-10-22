package org.mag.framework.mybatis.helper;

import org.mag.framework.mybatis.enums.DataBaseType;

import java.util.List;

/**
 * 数据库助手（对应旧系统 DataBaseHelper；mag 为单一 MySQL 数据源，简化实现）。
 *
 * @author mag-v2
 */
public final class DataBaseHelper {

    private DataBaseHelper() {
    }

    /**
     * 获取当前数据源对应的数据库类型
     *
     * @return 数据库类型枚举
     */
    public static DataBaseType getDataBaseType() {
        return DataBaseType.MY_SQL;
    }

    /**
     * 获取指定数据源对应的数据库类型
     */
    public static DataBaseType getDataBaseType(String dsName) {
        return DataBaseType.MY_SQL;
    }

    /**
     * MySQL find_in_set 表达式（对齐旧系统实现）。
     */
    public static String findInSet(Object var1, String var2) {
        String var = String.valueOf(var1);
        return "find_in_set('" + var + "' , " + var2 + ") <> 0";
    }

    /**
     * 获取数据源名称列表
     */
    public static List<String> getDataSourceNameList() {
        return List.of("master");
    }
}