package org.mag.alarm.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.security.MagOperatorContext;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagAuditLog;
import org.mag.domain.mapper.MagAuditLogMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 操作审计组件（哈希链，只允许查询与追加）。
 *
 * <p>移植 ruoyi-mag MagController auditList/auditAdd（逻辑逐行一致：按 ts 取末行
 * prevHash + sha256(canon|prevHash)，canon = operator|action|resource|ts），
 * 并承接旧 @Log(title, businessType) 操作日志的 v2 落点——旧 @Log 只写框架
 * sys_oper_log 且与 /mag/audit 无关，v2 业务变更统一经 {@link #record} 追加到
 * audit_log（action 风格对齐既有行 mission.create，subjectType 标注业务域）。</p>
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.alarm", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAuditLogService {

    private final MagAuditLogMapper auditLogMapper;

    /**
     * 查询（/mag/audit/list，条件与旧栈逐行一致：action/operator/subjectType 等值 + ts 倒序）。
     */
    public PageResult<MagAuditLog> list(MagAuditLog query, PageQuery pageQuery) {
        Page<MagAuditLog> page = pageQuery.build();
        auditLogMapper.selectPage(page, auditCondition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    /**
     * 追加（/mag/audit POST，与旧栈逐行一致：末行 prevHash + 哈希链，插入即生效）。
     */
    public MagAuditLog append(MagAuditLog bo) {
        MagAuditLog last = auditLogMapper.selectOne(
            new LambdaQueryWrapper<MagAuditLog>().orderByDesc(MagAuditLog::getTs).last("LIMIT 1"));
        String canon = bo.getOperator() + "|" + bo.getAction() + "|" + bo.getResource()
            + "|" + (bo.getTs() != null ? bo.getTs() : LocalDateTime.now());
        bo.setPrevHash(last != null ? last.getHash() : "0");
        bo.setHash(sha256(canon + "|" + bo.getPrevHash()));
        if (bo.getTs() == null) {
            bo.setTs(LocalDateTime.now());
        }
        auditLogMapper.insert(bo);
        return bo;
    }

    /**
     * 旧 @Log 落点：业务变更写一条操作审计（失败不阻断主流程，沿用旧栈
     * "审计写入失败不阻断主流程"的容忍语义）。
     *
     * <p>ts 截到毫秒（datetime(3) 落库精度）保证 canon 可复算；
     * detail 为 json 列，写入 {"title":...} 对象；ip 取 X-Forwarded-For 首跳
     * （与旧栈客户端 IP 取法一致），ip/user_agent 按列宽截断防 1406。</p>
     *
     * @param action      动作，对齐 audit_log 既有行风格（alarm.create / alarm.update / alarm.delete）
     * @param subjectType 主体类型（业务域，如 alarm）
     * @param resource    资源标识（如 alarm:12）
     * @param title       旧 @Log(title) 标题
     */
    public void record(String action, String subjectType, String resource, String title) {
        try {
            MagAuditLog row = new MagAuditLog();
            row.setOperator(MagOperatorContext.current());
            row.setAction(action);
            row.setSubjectType(subjectType);
            row.setResource(cut(resource, 128));
            row.setDetail(jsonTitle(title));
            row.setIp(cut(clientIp(), 64));
            row.setUserAgent(cut(userAgent(), 256));
            row.setTs(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
            append(row);
        } catch (Exception ignored) {
            /* 审计写入失败不阻断主流程 */
        }
    }

    private LambdaQueryWrapper<MagAuditLog> auditCondition(MagAuditLog q) {
        return new LambdaQueryWrapper<MagAuditLog>()
            .eq(StringUtils.isNotBlank(q.getAction()), MagAuditLog::getAction, q.getAction())
            .eq(StringUtils.isNotBlank(q.getOperator()), MagAuditLog::getOperator, q.getOperator())
            .eq(StringUtils.isNotBlank(q.getSubjectType()), MagAuditLog::getSubjectType, q.getSubjectType())
            .orderByDesc(MagAuditLog::getTs);
    }

    private static String jsonTitle(String title) {
        String safe = title == null ? "" : title.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"title\":\"" + safe + "\"}";
    }

    private static String clientIp() {
        ServletRequestAttributes attrs =
            (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return null;
        }
        String xff = attrs.getRequest().getHeader("X-Forwarded-For");
        if (StringUtils.isNotBlank(xff)) {
            return xff.split(",")[0].trim();
        }
        return attrs.getRequest().getRemoteAddr();
    }

    private static String userAgent() {
        ServletRequestAttributes attrs =
            (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest().getHeader("User-Agent");
    }

    private static String cut(String value, int max) {
        return value != null && value.length() > max ? value.substring(0, max) : value;
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return hex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 为 JVM 必备算法；此处与旧栈 hutool 兜底等价（同算法同输出）
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
