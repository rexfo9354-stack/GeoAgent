package org.mag.knsvc.web;

import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 统一异常 → R.fail；业务异常返回原因，未知异常脱敏为通用文案。
 */
@Slf4j
@RestControllerAdvice
public class MagKnowledgeExceptionHandler {

    @ExceptionHandler(ServiceException.class)
    public R<Void> service(ServiceException e) {
        return R.fail(e.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public R<Void> notFound(NoResourceFoundException e) {
        return R.fail(404, "资源不存在");
    }

    @ExceptionHandler(Exception.class)
    public R<Void> unknown(Exception e) {
        log.error("knowledge-service unexpected error", e);
        return R.fail("服务内部错误");
    }
}
