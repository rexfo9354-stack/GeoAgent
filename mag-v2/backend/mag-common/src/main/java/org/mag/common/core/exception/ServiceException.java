package org.mag.common.core.exception;

import lombok.Getter;

/**
 * 通用业务异常。
 *
 * @author mag-v2
 */
@Getter
public class ServiceException extends RuntimeException {

    private final int code;

    public ServiceException(String message) {
        super(message);
        this.code = 500;
    }

    public ServiceException(int code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * 带占位符格式化消息（对应旧系统 StrUtil.format 的 {} 风格）。
     */
    public ServiceException(String message, Object... args) {
        this(500, formatMessage(message, args));
    }

    private static String formatMessage(String message, Object... args) {
        if (args == null || args.length == 0 || message == null) {
            return message;
        }
        try {
            return String.format(message.replace("{}", "%s"), args);
        } catch (Exception ignore) {
            return message;
        }
    }
}