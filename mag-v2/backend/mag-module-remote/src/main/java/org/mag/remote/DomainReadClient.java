package org.mag.remote;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.mag.infra.tenant.TenantContext;
import org.mag.infra.web.MagInternalQueryPermit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调用领域进程的 /internal/{domain}/query。有登录态就转发，没有则带内部密钥。
 */
@Service
@RequiredArgsConstructor
public class DomainReadClient {

    private final RestTemplate magRestTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mag.device.base-url:${MAG_DEVICE_BASE_URL:http://127.0.0.1:8093}}")
    private String deviceBaseUrl;

    @Value("${mag.mission.base-url:${MAG_MISSION_BASE_URL:http://127.0.0.1:8087}}")
    private String missionBaseUrl;

    @Value("${mag.spatial.base-url:${MAG_SPATIAL_BASE_URL:http://127.0.0.1:8094}}")
    private String spatialBaseUrl;

    @Value("${mag.product.base-url:${MAG_PRODUCT_BASE_URL:http://127.0.0.1:8097}}")
    private String productBaseUrl;

    @Value("${mag.stream.base-url:${MAG_STREAM_BASE_URL:http://127.0.0.1:8098}}")
    private String streamBaseUrl;

    @Value("${mag.alarm.base-url:${MAG_ALARM_BASE_URL:http://127.0.0.1:8096}}")
    private String alarmBaseUrl;

    @Value("${mag.internal.key:${mag.mission.internal-key:}}")
    private String internalKey;

    public List<JsonNode> list(String domain, String op, Map<String, Object> args) {
        JsonNode data = call(domain, op, args);
        if (data == null || data.isNull()) {
            return List.of();
        }
        if (!data.isArray()) {
            throw new ServiceException(domain + " " + op + " 返回的不是列表");
        }
        List<JsonNode> out = new ArrayList<>(data.size());
        data.forEach(out::add);
        return out;
    }

    public JsonNode one(String domain, String op, Map<String, Object> args) {
        JsonNode data = call(domain, op, args);
        if (data == null || data.isNull() || data.isMissingNode()) {
            return null;
        }
        return data;
    }

    public int integer(String domain, String op, Map<String, Object> args) {
        JsonNode data = call(domain, op, args);
        return data == null || !data.isNumber() ? 0 : data.asInt();
    }

    public long longValue(String domain, String op, Map<String, Object> args) {
        JsonNode data = call(domain, op, args);
        return data == null || !data.isNumber() ? 0L : data.asLong();
    }

    public JsonNode call(String domain, String op, Map<String, Object> args) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (args != null) {
            body.putAll(args);
        }
        body.put("op", op);
        String url = base(domain) + "/internal/" + domain + "/query";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        applyAuth(headers);
        try {
            String raw = magRestTemplate.postForObject(url, new HttpEntity<>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(raw == null ? "" : raw);
            if (root.path("code").asInt(500) != 200) {
                String msg = root.path("msg").asText("");
                throw new ServiceException(StringUtils.hasText(msg) ? msg : domain + " 查询失败");
            }
            return root.get("data");
        } catch (ServiceException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ServiceException(domain + " 服务不可用");
        } catch (Exception ex) {
            throw new ServiceException(domain + " 查询结果无法解析");
        }
    }

    private void applyAuth(HttpHeaders headers) {
        Long tenantId = TenantContext.get();
        if ((tenantId == null || tenantId <= 0)
            && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes current) {
            String header = current.getRequest().getHeader("X-Mag-Tenant-Id");
            if (StringUtils.hasText(header)) {
                try {
                    tenantId = Long.parseLong(header.trim());
                } catch (NumberFormatException ignored) {
                    tenantId = null;
                }
            }
        }
        if (tenantId != null && tenantId > 0) {
            headers.set("X-Mag-Tenant-Id", String.valueOf(tenantId));
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(auth)) {
                headers.set(HttpHeaders.AUTHORIZATION, auth);
                return;
            }
        }
        if (!StringUtils.hasText(internalKey)) {
            throw new ServiceException("未配置 mag.internal.key");
        }
        headers.set(MagInternalQueryPermit.HEADER, internalKey);
    }

    private String base(String domain) {
        String url = switch (domain) {
            case "device" -> deviceBaseUrl;
            case "mission" -> missionBaseUrl;
            case "spatial" -> spatialBaseUrl;
            case "product" -> productBaseUrl;
            case "stream" -> streamBaseUrl;
            case "alarm" -> alarmBaseUrl;
            default -> throw new ServiceException("未知领域: " + domain);
        };
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
