package org.mag.infra.web;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import jakarta.servlet.ServletException;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：与旧系统行为一致——HTTP 200 + body code（401 未登录 / 500 业务失败）。
 * <p>
 * 逐面移植旧栈 ruoyi-common-web GlobalExceptionHandler 的固定文案面（本回合起按
 * open-api/契约 diff 实测补齐，动态文案面——如带随机错误编号的兜底——不承接）：
 * 400 参数解析失败 / 405 方法不支持 / 500 参数类型不匹配 / 500 servlet 族。
 *
 * @author mag-v2
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NotLoginException.class)
    public R<Void> handleNotLogin(NotLoginException e) {
        return R.fail(R.UNAUTHORIZED, "未登录或登录已过期");
    }

    /**
     * 权限码校验失败（对应旧系统 ruoyi-common-satoken SaTokenExceptionHandler.handleNotPermissionException）：
     * 与旧栈一致 HTTP 200 + body code 403。
     * <p>
     * 说明：旧栈该类位于 ruoyi-common-satoken；本移植已把其中的 NotLoginException 面并入本处理器，
     * 但漏移植了 NotPermission/NotRole 两面，导致无权限访问此前落入兜底 → 500「系统异常」。
     * 此处补齐以恢复旧栈契约（本面 golden 仅用超管，不受影响）。
     */
    @ExceptionHandler(NotPermissionException.class)
    public R<Void> handleNotPermission(NotPermissionException e, jakarta.servlet.http.HttpServletRequest request) {
        log.error("请求地址'{}',权限码校验失败'{}'", request.getRequestURI(), e.getMessage());
        return R.fail(R.FORBIDDEN, "没有访问权限，请联系管理员授权");
    }

    /**
     * 角色校验失败（对应旧系统 ruoyi-common-satoken SaTokenExceptionHandler.handleNotRoleException）：
     * 与旧栈一致 HTTP 200 + body code 403。
     */
    @ExceptionHandler(NotRoleException.class)
    public R<Void> handleNotRole(NotRoleException e, jakarta.servlet.http.HttpServletRequest request) {
        log.error("请求地址'{}',角色校验失败'{}'", request.getRequestURI(), e.getMessage());
        return R.fail(R.FORBIDDEN, "没有访问权限，请联系管理员授权");
    }

    @ExceptionHandler(ServiceException.class)
    public R<Void> handleService(ServiceException e) {
        return R.fail(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
            .map(FieldError::getDefaultMessage)
            .findFirst()
            .orElse("参数校验失败");
        return R.fail(msg);
    }

    /** 请求体不可读（畸形 JSON 等）——旧栈 HttpMessageNotReadable 面：400 固定文案 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public R<Void> handleNotReadable(HttpMessageNotReadableException e, jakarta.servlet.http.HttpServletRequest request) {
        log.error("请求地址'{}', 参数解析失败: {}", request.getRequestURI(), e.getMessage());
        return R.fail(R.BAD_REQUEST, "请求参数格式错误");
    }

    /** 路径/参数类型绑定失败——旧栈同款 500 文案（含参数名、期望类型、输入值） */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public R<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return R.fail(String.format(
            "请求参数类型不匹配，参数[%s]要求类型为：'%s'，但输入值为：'%s'",
            e.getName(), e.getRequiredType().getName(), e.getValue()));
    }

    /** 请求方法不支持——旧栈同款 405 信封（msg 取 Spring 原文，双侧同版本同文案） */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public R<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return R.fail(R.BAD_METHOD, e.getMessage());
    }

    /** 找不到路由——旧栈同款 404 信封（Spring 6.1 起对未匹配路径抛 NoResourceFoundException） */
    @ExceptionHandler(NoResourceFoundException.class)
    public R<Void> handleNoResourceFound(NoResourceFoundException e, jakarta.servlet.http.HttpServletRequest request) {
        log.error("请求地址'{}'不存在.", request.getRequestURI());
        return R.fail(R.NOT_FOUND, "请求地址不存在");
    }

    /** 找不到路由（显式开启 throw-exception-if-no-handler-found 时的旧式异常） */
    @ExceptionHandler(NoHandlerFoundException.class)
    public R<Void> handleNoHandlerFound(NoHandlerFoundException e, jakarta.servlet.http.HttpServletRequest request) {
        log.error("请求地址'{}'不存在.", request.getRequestURI());
        return R.fail(R.NOT_FOUND, "请求地址不存在");
    }

    /** servlet 族（如 415 媒体类型不支持）——旧栈 handleServletException 固定文案 */
    @ExceptionHandler(ServletException.class)
    public R<Void> handleServlet(ServletException e) {
        log.error("servlet 异常: {}", e.getMessage());
        return R.fail("发生未知异常，请联系管理员");
    }

    @ExceptionHandler(Exception.class)
    public R<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return R.fail("系统异常，请稍后重试");
    }
}