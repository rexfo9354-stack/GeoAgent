package org.mag.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.dify.MagDifyLinkMapper;
import org.mag.common.core.exception.ServiceException;
import org.mag.security.model.LoginUser;
import org.mag.security.utils.LoginHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * MAG 登录态 → Dify 控制台三枚 Cookie 换票。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagDifySsoService {

    private final MagDifyLinkMapper linkMapper;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = createRest();

    private static RestTemplate createRest() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000);
        f.setReadTimeout(30000);
        return new RestTemplate(f);
    }

    @Value("${mag.dify.sso.enabled:false}")
    private boolean enabled;

    @Value("${mag.dify.sso.base-url:}")
    private String baseUrl;

    @Value("${mag.dify.sso.inner-key:}")
    private String innerKey;

    /** 换票成功后浏览器跳转；默认同域 /dify/apps，未建 basePath 时可改为 http://127.0.0.1:3080/apps */
    @Value("${mag.dify.sso.redirect-url:http://127.0.0.1:3080/apps}")
    private String redirectUrl;

    public Map<String, Object> openSession(HttpServletResponse response) {
        if (!enabled) {
            throw new ServiceException("Dify SSO 未启用（mag.dify.sso.enabled=false）");
        }
        if (baseUrl == null || baseUrl.isBlank() || innerKey == null || innerKey.isBlank()) {
            throw new ServiceException("Dify SSO 未配置 base-url / inner-key");
        }
        LoginUser lu = LoginHelper.getLoginUser();
        if (lu == null || lu.getUserId() == null || lu.getTenantId() == null) {
            throw new ServiceException("未登录");
        }
        Long userId = lu.getUserId();
        Long tenantId = lu.getTenantId();
        String role = mapRole(lu);
        String email = "mag-" + userId + "@mag.local";
        String name = lu.getUsername() != null && !lu.getUsername().isBlank()
            ? lu.getUsername()
            : ("mag-user-" + userId);
        String tenantName = "tenant-" + tenantId;

        Map<String, Object> link = linkMapper.find(tenantId, userId);
        String knownAccount = link == null ? null : str(link.get("difyAccountId"));
        String knownTenant = link == null ? null : str(link.get("difyTenantId"));
        if (knownTenant == null || knownTenant.isBlank()) {
            knownTenant = linkMapper.findAnyTenantWorkspace(tenantId);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mag_user_id", String.valueOf(userId));
        body.put("mag_tenant_id", String.valueOf(tenantId));
        body.put("email", email);
        body.put("name", name);
        body.put("tenant_name", tenantName);
        body.put("role", role);
        if (knownAccount != null && !knownAccount.isBlank()) {
            body.put("dify_account_id", knownAccount);
        }
        if (knownTenant != null && !knownTenant.isBlank()) {
            body.put("dify_tenant_id", knownTenant);
        }

        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Inner-Api-Key", innerKey.trim());

        String url = baseUrl.replaceAll("/$", "") + "/inner/api/mag/session";
        try {
            ResponseEntity<String> resp = restTemplate.postForEntity(url, new HttpEntity<>(body, h), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            if (root.path("result").asText("").equalsIgnoreCase("fail")) {
                throw new ServiceException("Dify 换票失败: " + root.path("message").asText("unknown"));
            }
            String difyAccountId = root.path("dify_account_id").asText();
            String difyTenantId = root.path("dify_tenant_id").asText();
            String difyRole = root.path("role").asText(role);
            JsonNode tokens = root.path("tokens");
            if (tokens.isMissingNode() || !tokens.has("access_token")) {
                throw new ServiceException("Dify 换票响应缺少 tokens");
            }
            writeCookie(response, "access_token", tokens.path("access_token").asText(), true, 60 * 60);
            writeCookie(response, "refresh_token", tokens.path("refresh_token").asText(), true, 60 * 60 * 24 * 30);
            writeCookie(response, "csrf_token", tokens.path("csrf_token").asText(), false, 60 * 60);

            if (link == null) {
                linkMapper.insert(tenantId, userId, difyTenantId, difyAccountId, difyRole);
            } else {
                linkMapper.update(tenantId, userId, difyTenantId, difyAccountId, difyRole);
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("redirect", redirectUrl);
            out.put("difyAccountId", difyAccountId);
            out.put("difyTenantId", difyTenantId);
            out.put("role", difyRole);
            return out;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.warn("dify sso fail: {}", e.getMessage());
            throw new ServiceException("Dify SSO 调用失败: " + e.getMessage());
        }
    }

    public void clearSession(HttpServletResponse response) {
        clearCookie(response, "access_token");
        clearCookie(response, "refresh_token");
        clearCookie(response, "csrf_token");
    }

    private static String mapRole(LoginUser lu) {
        Set<String> roles = lu.getRolePermission();
        if (LoginHelper.isSuperAdmin() || containsAny(roles, "admin", "tenant_admin", "超级管理员", "管理员")) {
            return "owner";
        }
        if (containsAny(roles, "editor", "planner", "规划", "编辑")) {
            return "editor";
        }
        if (containsAny(roles, "dataset", "knowledge", "知识")) {
            return "dataset_operator";
        }
        return "normal";
    }

    private static boolean containsAny(Set<String> roles, String... keys) {
        if (roles == null || roles.isEmpty()) return false;
        for (String r : roles) {
            if (r == null) continue;
            String low = r.toLowerCase(Locale.ROOT);
            for (String k : keys) {
                if (low.contains(k.toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    private static void writeCookie(HttpServletResponse response, String name, String value, boolean httpOnly, int maxAge) {
        response.addHeader("Set-Cookie",
            name + "=" + value
                + "; Path=/; Max-Age=" + maxAge
                + "; SameSite=Lax"
                + (httpOnly ? "; HttpOnly" : ""));
    }

    private static void clearCookie(HttpServletResponse response, String name) {
        response.addHeader("Set-Cookie",
            name + "=; Path=/; Max-Age=0; SameSite=Lax; HttpOnly");
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
