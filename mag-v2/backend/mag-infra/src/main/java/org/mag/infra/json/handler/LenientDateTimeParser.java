package org.mag.infra.json.handler;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 宽松日期时间解析（移植 ruoyi-common-json Custom*Deserializer 依赖的 Hutool DateUtil.parse
 * 常用子集，v2 不引 hutool-core，以 java.time 多格式依次尝试等价实现）。
 *
 * @author mag-v2
 */
final class LenientDateTimeParser {

    /** 按优先级依次尝试的时间格式（旧系统响应格式在前，ISO 其后） */
    private static final List<DateTimeFormatter> DATETIME_PATTERNS = List.of(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    );

    /** 仅日期输入（等价 Hutool 解析到当日零点） */
    private static final List<DateTimeFormatter> DATE_PATTERNS = List.of(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    private LenientDateTimeParser() {
    }

    /**
     * @return 解析结果；无法识别的格式返回 null（空串返回 null，同旧实现）
     */
    static LocalDateTime parseOrNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        for (DateTimeFormatter pattern : DATETIME_PATTERNS) {
            try {
                return LocalDateTime.parse(value, pattern);
            } catch (DateTimeParseException ignored) {
                // 尝试下一格式
            }
        }
        for (DateTimeFormatter pattern : DATE_PATTERNS) {
            try {
                return LocalDate.parse(value, pattern).atStartOfDay();
            } catch (DateTimeParseException ignored) {
                // 尝试下一格式
            }
        }
        return null;
    }
}
