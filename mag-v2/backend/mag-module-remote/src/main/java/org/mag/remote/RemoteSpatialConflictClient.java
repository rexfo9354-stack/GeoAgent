package org.mag.remote;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.mag.infra.web.MagInternalQueryPermit;
import org.mag.spatial.api.SpatialConflictClient;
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

@Service
@RequiredArgsConstructor
public class RemoteSpatialConflictClient implements SpatialConflictClient {

    private final RestTemplate magRestTemplate;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Value("${mag.spatial.base-url:${MAG_SPATIAL_BASE_URL:http://127.0.0.1:8094}}")
    private String spatialBaseUrl;

    @Value("${mag.internal.key:${mag.mission.internal-key:}}")
    private String internalKey;

    @Override
    public boolean routeHasNfzConflict(Long projectId, List<double[]> route) {
        if (route == null || route.isEmpty()) {
            return false;
        }
        Map<String, Object> geometry = new LinkedHashMap<>();
        geometry.put("type", "LineString");
        List<List<Double>> coords = new ArrayList<>();
        for (double[] pt : route) {
            if (pt != null && pt.length >= 2) {
                coords.add(List.of(pt[0], pt[1]));
            }
        }
        geometry.put("coordinates", coords);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", projectId);
        body.put("geometry", geometry);
        String base = spatialBaseUrl.endsWith("/")
            ? spatialBaseUrl.substring(0, spatialBaseUrl.length() - 1) : spatialBaseUrl;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(auth)) {
                headers.set(HttpHeaders.AUTHORIZATION, auth);
            }
        }
        if (!headers.containsKey(HttpHeaders.AUTHORIZATION)) {
            if (!StringUtils.hasText(internalKey)) {
                throw new ServiceException("未配置 mag.internal.key");
            }
            headers.set(MagInternalQueryPermit.HEADER, internalKey);
        }
        try {
            String raw = magRestTemplate.postForObject(
                base + "/mag/spatial/conflict-check", new HttpEntity<>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(raw == null ? "" : raw);
            if (root.path("code").asInt(500) != 200) {
                throw new ServiceException("禁飞检查失败");
            }
            return root.path("data").path("hasConflict").asBoolean(false);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ServiceException("空间服务不可用");
        } catch (Exception ex) {
            throw new ServiceException("禁飞检查结果无法解析");
        }
    }
}
