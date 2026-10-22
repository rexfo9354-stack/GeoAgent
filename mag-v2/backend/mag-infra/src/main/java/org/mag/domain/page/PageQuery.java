package org.mag.domain.page;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.mag.common.core.exception.ServiceException;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 分页查询实体类（移植 ruoyi-common-mybatis PageQuery，行为一致：
 * pageNum 缺省 1、pageSize 缺省 Integer.MAX_VALUE 即查全部；
 * orderByColumn/isAsc 支持多字段排序，驼峰自动转下划线）。
 *
 * <p>用法：{isAsc:"asc",orderByColumn:"id"} order by id asc；
 * {isAsc:"asc",orderByColumn:"id,createTime"} order by id asc, create_time asc；
 * 兼容前端排序类型 ascending/descending。</p>
 *
 * @author mag-v2
 */
@Data
@NoArgsConstructor
public class PageQuery implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 分页大小
     */
    private Integer pageSize;

    /**
     * 当前页数
     */
    private Integer pageNum;

    /**
     * 排序列
     */
    private String orderByColumn;

    /**
     * 排序的方向 desc 或者 asc
     */
    private String isAsc;

    /**
     * 当前记录起始索引 默认值
     */
    public static final int DEFAULT_PAGE_NUM = 1;

    /**
     * 每页显示记录数 默认值 默认查全部
     */
    public static final int DEFAULT_PAGE_SIZE = Integer.MAX_VALUE;

    /**
     * 仅支持字母、数字、下划线、空格、逗号、小数点（支持多个字段排序）
     */
    private static final String SQL_PATTERN = "[a-zA-Z0-9_\\ \\,\\.]+";

    /**
     * 构建分页对象。
     *
     * @param <T> 分页记录类型
     * @return MyBatis-Plus 分页对象
     */
    public <T> Page<T> build() {
        Integer pageNum = this.pageNum == null ? DEFAULT_PAGE_NUM : this.pageNum;
        Integer pageSize = this.pageSize == null ? DEFAULT_PAGE_SIZE : this.pageSize;
        if (pageNum <= 0) {
            pageNum = DEFAULT_PAGE_NUM;
        }
        Page<T> page = new Page<>(pageNum, pageSize);
        List<OrderItem> orderItems = buildOrderItem();
        if (!orderItems.isEmpty()) {
            page.addOrder(orderItems);
        }
        return page;
    }

    /**
     * 构建排序
     */
    private List<OrderItem> buildOrderItem() {
        if (isBlank(orderByColumn) || isBlank(isAsc)) {
            return List.of();
        }
        String orderBy = escapeOrderBySql(orderByColumn);
        orderBy = toUnderScoreCase(orderBy);

        // 兼容前端排序类型
        String orderDirection = isAsc.replace("ascending", "asc").replace("descending", "desc");

        String[] orderByArr = orderBy.split(",");
        String[] isAscArr = orderDirection.split(",");
        if (isAscArr.length != 1 && isAscArr.length != orderByArr.length) {
            throw new ServiceException("排序参数有误");
        }

        List<OrderItem> list = new ArrayList<>();
        // 每个字段各自排序
        for (int i = 0; i < orderByArr.length; i++) {
            String orderByStr = orderByArr[i];
            String isAscStr = isAscArr.length == 1 ? isAscArr[0] : isAscArr[i];
            if ("asc".equals(isAscStr)) {
                list.add(OrderItem.asc(orderByStr));
            } else if ("desc".equals(isAscStr)) {
                list.add(OrderItem.desc(orderByStr));
            } else {
                throw new ServiceException("排序参数有误");
            }
        }
        return list;
    }

    /**
     * 获取当前页起始行号（仅请求侧使用，不参与响应序列化）。
     *
     * @return 起始行号
     */
    public Integer getFirstNum() {
        Integer currentPageNum = this.pageNum == null ? DEFAULT_PAGE_NUM : this.pageNum;
        Integer currentPageSize = this.pageSize == null ? DEFAULT_PAGE_SIZE : this.pageSize;
        if (currentPageNum <= 0) {
            currentPageNum = DEFAULT_PAGE_NUM;
        }
        return (currentPageNum - 1) * currentPageSize;
    }

    /**
     * 构造分页查询对象。
     *
     * @param pageSize 分页大小
     * @param pageNum  当前页码
     */
    public PageQuery(Integer pageSize, Integer pageNum) {
        this.pageSize = pageSize;
        this.pageNum = pageNum;
    }

    /**
     * 检查字符，防止注入绕过（仅支持字母、数字、下划线、空格、逗号、小数点）
     */
    private static String escapeOrderBySql(String value) {
        if (!isBlank(value) && !value.matches(SQL_PATTERN)) {
            throw new IllegalArgumentException("参数不符合规范，不能进行查询");
        }
        return value;
    }

    /**
     * 驼峰转下划线命名
     */
    private static String toUnderScoreCase(String str) {
        StringBuilder sb = new StringBuilder(str.length());
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isBlank(String str) {
        return str == null || str.isBlank();
    }
}
