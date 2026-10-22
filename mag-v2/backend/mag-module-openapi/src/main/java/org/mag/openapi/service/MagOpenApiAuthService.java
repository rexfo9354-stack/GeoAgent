package org.mag.openapi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.domain.entity.MagApiClient;
import org.mag.domain.mapper.MagApiClientMapper;
import org.mag.openapi.web.MagOpenApiRateLimiter;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 开放 API 鉴权（移植旧 MagOpenApiAuthService）。
 * <p>
 * authenticate 顺序逐行一致：头空检 → 时间戳解析 → ±5min 偏斜 → 查库(status=active，进程内缓存)
 * → 过期 → 签名 sha256Hex(clientId\n{ts}\nMETHOD\npath\n{存储secret}) equalsIgnoreCase(signature.trim())
 * → 分钟窗限流（默认 600 RPM）。签名用【存储值】而非明文。
 * tokenGrant：查库(active) → sha256(input)==存储 或 输入==存储（存储值可直用）→ 过期。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagOpenApiAuthService {

    /** 时间戳最大偏斜（毫秒）：±5 分钟 */
    private static final long MAX_SKEW_MS = 5 * 60_000L;

    private final MagApiClientMapper apiClientMapper;
    private final MagOpenApiRateLimiter rateLimiter;

    /** 鉴权成功路径的客户端缓存（旧栈同款：computeIfAbsent，进程生命周期） */
    private final Map<String, MagApiClient> clientCache = new ConcurrentHashMap<>();

    /**
     * 签名鉴权。失败一律抛 ServiceException（由拦截器渲染为 401 裸信封）。
     */
    public MagApiClient authenticate(String clientId, String timestamp, String signature,
                                     String method, String path) {
        if (StringUtils.isBlank(clientId) || StringUtils.isBlank(timestamp) || StringUtils.isBlank(signature)) {
            throw new ServiceException("缺少开放 API 鉴权头：X-Mag-Client-Id / X-Mag-Timestamp / X-Mag-Signature");
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            throw new ServiceException("X-Mag-Timestamp 无效");
        }
        if (Math.abs(System.currentTimeMillis() - ts) > MAX_SKEW_MS) {
            throw new ServiceException("请求时间戳过期");
        }
        MagApiClient client = clientCache.computeIfAbsent(clientId, id ->
            apiClientMapper.selectOne(new LambdaQueryWrapper<MagApiClient>()
                .eq(MagApiClient::getClientId, id)
                .eq(MagApiClient::getStatus, "active")
                .last("LIMIT 1")));
        if (client == null) {
            throw new ServiceException("无效的 client_id");
        }
        if (client.getExpireAt() != null && client.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new ServiceException("客户端已过期");
        }
        String payload = clientId + "\n" + timestamp + "\n" + method.toUpperCase(Locale.ROOT) + "\n" + path;
        String expected = sha256Hex(payload + "\n" + client.getClientSecret());
        if (!expected.equalsIgnoreCase(signature.trim())) {
            throw new ServiceException("签名验证失败");
        }
        rateLimiter.check(clientId, client.getRateLimitRpm() != null ? client.getRateLimitRpm() : 600);
        return client;
    }

    /**
     * client_credentials 换票。失败抛 ServiceException（由全局异常处理渲染为 200+500 信封）。
     */
    public MagApiClient tokenGrant(String clientId, String clientSecret) {
        MagApiClient client = apiClientMapper.selectOne(new LambdaQueryWrapper<MagApiClient>()
            .eq(MagApiClient::getClientId, clientId)
            .eq(MagApiClient::getStatus, "active")
            .last("LIMIT 1"));
        if (client == null) {
            throw new ServiceException("client_id 无效");
        }
        String stored = client.getClientSecret();
        // 与旧栈 hutool 对齐：null 不摘要返回 null → 两支比较均不匹配 → client_secret 无效
        String hash = sha256Hex(clientSecret);
        if (!stored.equalsIgnoreCase(hash) && !stored.equals(clientSecret)) {
            throw new ServiceException("client_secret 无效");
        }
        if (client.getExpireAt() != null && client.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new ServiceException("客户端已过期");
        }
        return client;
    }

    /**
     * SHA-256 十六进制（小写）。与旧栈 hutool DigestUtil.sha256Hex 同算法同输出；
     * 本地实现的原因：hutool-crypto 只在 mag-security 模块（audit 摘要先例同样本地实现）。
     * null 输入返回 null（hutool 对 null 不摘要）。
     */
    public static String sha256Hex(String input) {
        if (input == null) {
            return null;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
