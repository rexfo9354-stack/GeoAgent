package org.mag.spatialsvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mag.common.core.exception.ServiceException;
import org.mag.infra.web.MagInternalQueryPermit;
import org.mag.spatial.infra.PostgisTrackSource;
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
public class HttpPostgisTrackSource implements PostgisTrackSource {

    private final RestTemplate magRestTemplate;
    private final ObjectMapper objectMapper;
    private final String streamBaseUrl;
    private final String internalKey;

    public HttpPostgisTrackSource(RestTemplate magRestTemplate, ObjectMapper objectMapper,
                                  @Value("${mag.stream.base-url:${MAG_STREAM_BASE_URL:http://127.0.0.1:8098}}") String streamBaseUrl,
                                  @Value("${mag.internal.key:${mag.mission.internal-key:}}") String internalKey) {
        this.magRestTemplate = magRestTemplate;
        this.objectMapper = objectMapper;
        this.streamBaseUrl = streamBaseUrl.endsWith("/") ? streamBaseUrl.substring(0, streamBaseUrl.length() - 1) : streamBaseUrl;
        this.internalKey = internalKey;
    }

    @Override
    public List<Map<String, Object>> loadTrackPoints() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(auth)) {
                headers.set(HttpHeaders.AUTHORIZATION, auth);
            } else {
                headers.set(MagInternalQueryPermit.HEADER, requiredKey());
            }
        } else {
            headers.set(MagInternalQueryPermit.HEADER, requiredKey());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("op", "listTrackPointsForPostgis");
        try {
            String raw = magRestTemplate.postForObject(
                streamBaseUrl + "/internal/stream/query", new HttpEntity<>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(raw == null ? "" : raw);
            if (root.path("code").asInt(500) != 200) {
                throw new ServiceException("遥测服务查询失败");
            }
            JsonNode data = root.get("data");
            if (data == null || !data.isArray()) {
                return List.of();
            }
            List<Map<String, Object>> rows = new ArrayList<>(data.size());
            for (JsonNode row : data) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("wkt", row.path("wkt").asText());
                item.put("device_id", row.path("device_id").isNumber() ? row.path("device_id").asLong() : null);
                item.put("ts", row.path("ts").isNumber() ? row.path("ts").asLong() : null);
                item.put("heading", row.path("heading").isNumber() ? row.path("heading").asDouble() : 0);
                rows.add(item);
            }
            return rows;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ServiceException("遥测服务不可用");
        } catch (Exception ex) {
            throw new ServiceException("航迹点无法解析");
        }
    }

    private String requiredKey() {
        if (!StringUtils.hasText(internalKey)) {
            throw new ServiceException("未配置 mag.internal.key");
        }
        return internalKey;
    }
}
