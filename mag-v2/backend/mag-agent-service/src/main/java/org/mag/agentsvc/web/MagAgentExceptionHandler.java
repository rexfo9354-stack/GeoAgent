package org.mag.agentsvc.web;

import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class MagAgentExceptionHandler {

    @ExceptionHandler(ServiceException.class)
    public R<Void> handleService(ServiceException e) {
        return R.fail(e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public R<Void> handleOther(Exception e) {
        log.warn("agent error: {}", e.getMessage());
        return R.fail(e.getMessage() == null ? "agent error" : e.getMessage());
    }
}
