package org.mag.framework.core.utils;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import org.springframework.beans.BeanUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 对象转换工具（对应旧系统 org.dromara.common.core.utils.MapstructUtils；
 * 基于 hutool BeanUtil 拷贝，避免引入 mapstruct 代码生成器）。
 *
 * @author mag-v2
 */
public final class MapstructUtils {

    private MapstructUtils() {
    }

    public static <T> T convert(Object source, Class<T> targetClass) {
        if (source == null) {
            return null;
        }
        T target;
        try {
            target = BeanUtils.instantiateClass(targetClass);
        } catch (Exception e) {
            throw new IllegalStateException("实例化目标类失败: " + targetClass.getName(), e);
        }
        BeanUtil.copyProperties(source, target, CopyOptions.create().setIgnoreError(true));
        return target;
    }

    public static <T> List<T> convert(Collection<?> sources, Class<T> targetClass) {
        if (sources == null) {
            return List.of();
        }
        return sources.stream().map(s -> convert(s, targetClass)).collect(Collectors.toList());
    }
}