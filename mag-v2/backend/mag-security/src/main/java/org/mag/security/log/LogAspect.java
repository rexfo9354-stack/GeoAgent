package org.mag.security.log;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.mag.framework.log.annotation.Log;
import org.mag.framework.log.domain.SysOperLog;
import org.mag.framework.log.event.OperLogEvent;
import org.mag.framework.web.utils.ServletUtils;
import org.mag.security.utils.LoginHelper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 操作日志切面（对应旧系统 LogAspect）：记录 @Log 方法调用为 SysOperLog 并发布事件，
 * 由 system 模块监听器落库 sys_oper_log。
 *
 * @author mag-v2
 */
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private final ApplicationEventPublisher eventPublisher;

    @Around("@annotation(controllerLog)")
    public Object around(ProceedingJoinPoint joinPoint, Log controllerLog) throws Throwable {
        long start = System.currentTimeMillis();
        SysOperLog operLog = new SysOperLog();
        operLog.setStatus("0");
        try {
            Object result = joinPoint.proceed();
            fill(controllerLog, joinPoint, operLog, System.currentTimeMillis() - start);
            eventPublisher.publishEvent(new OperLogEvent(operLog));
            return result;
        } catch (Exception e) {
            operLog.setStatus("1");
            operLog.setErrorMsg(e.getMessage());
            fill(controllerLog, joinPoint, operLog, System.currentTimeMillis() - start);
            eventPublisher.publishEvent(new OperLogEvent(operLog));
            throw e;
        }
    }

    private void fill(Log controllerLog, ProceedingJoinPoint joinPoint, SysOperLog operLog, long cost) {
        HttpServletRequest request = ServletUtils.getRequest();
        operLog.setTitle(controllerLog.title());
        operLog.setBusinessType(controllerLog.businessType().getCode());
        operLog.setMethod(joinPoint.getSignature().getDeclaringTypeName() + "." + joinPoint.getSignature().getName());
        operLog.setRequestMethod(request == null ? "" : request.getMethod());
        operLog.setOperName(LoginHelper.getUsername());
        operLog.setOperUrl(request == null ? "" : request.getRequestURI());
        operLog.setOperIp(ServletUtils.getClientIP());
        operLog.setCostTime(cost);
        operLog.setOperTime(LocalDateTime.now());
        if (controllerLog.saveRequest()) {
            String operParam = Arrays.stream(joinPoint.getArgs())
                .filter(a -> !(a instanceof HttpServletRequest) && !(a instanceof HttpServletResponse))
                .map(Object::toString)
                .collect(Collectors.joining(", "));
            operLog.setOperParam(truncate(operParam, 2000));
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}