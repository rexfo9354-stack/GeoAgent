package org.mag.common.core;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一返回体（与旧系统线格式兼容：code/msg/data）。
 *
 * @author mag-v2
 */
@Data
public class R<T> implements Serializable {

    public static final int SUCCESS = 200;
    public static final int FAIL = 500;
    public static final int UNAUTHORIZED = 401;
    public static final int FORBIDDEN = 403;
    public static final int BAD_REQUEST = 400;
    public static final int BAD_METHOD = 405;
    public static final int NOT_FOUND = 404;

    private int code;
    private String msg;
    private T data;

    public static <T> R<T> ok() {
        return build(SUCCESS, "操作成功", null);
    }

    public static <T> R<T> ok(String msg) {
        return build(SUCCESS, msg, null);
    }

    public static <T> R<T> ok(T data) {
        return build(SUCCESS, "操作成功", data);
    }

    /**
     * 成功返回消息与数据主体（对应旧系统 R.ok(String, T)）。
     */
    public static <T> R<T> ok(String msg, T data) {
        return build(SUCCESS, msg, data);
    }

    /**
     * 成功返回数据主体（对应旧系统 R.data(T)）。
     */
    public static <T> R<T> data(T data) {
        return build(SUCCESS, "操作成功", data);
    }

    /**
     * 成功返回空数据主体。
     */
    public static R<Void> data() {
        return build(SUCCESS, "操作成功", null);
    }

    public static <T> R<T> fail(String msg) {
        return build(FAIL, msg, null);
    }

    public static <T> R<T> fail() {
        return build(FAIL, "操作失败", null);
    }

    public static <T> R<T> fail(int code, String msg) {
        return build(code, msg, null);
    }

    public static <T> R<T> warn(String msg) {
        return build(FAIL, msg, null);
    }

    public static <T> R<T> warn(String msg, T data) {
        return build(FAIL, msg, data);
    }

    private static <T> R<T> build(int code, String msg, T data) {
        R<T> r = new R<>();
        r.setCode(code);
        r.setMsg(msg);
        r.setData(data);
        return r;
    }
}