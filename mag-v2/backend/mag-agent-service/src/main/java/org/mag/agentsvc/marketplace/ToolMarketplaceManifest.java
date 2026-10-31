package org.mag.agentsvc.marketplace;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * marketplace/tools/&lt;id&gt;/manifest.json
 */
@Data
public class ToolMarketplaceManifest {

    private String id;
    private String name;
    private String vendor;
    /** algo-http 等 */
    private String type = "algo-http";
    private String category;
    private String baseUrl;
    private String healthPath = "/health";
    private Integer timeoutSeconds = 30;
    private Map<String, Object> auth;
    private List<String> capabilities = new ArrayList<>();
    private List<ToolSpec> tools = new ArrayList<>();
    private List<Map<String, Object>> endpoints = new ArrayList<>();
    private Map<String, Object> runtime;
    private Map<String, Object> install;
    private String description;
    private String docsUrl;
    private String icon;
    private Integer sort = 100;
    private String status;

    /** 运行时：Redis 是否有安装记录 */
    private Boolean installed;
    private Boolean enabled;
    /** 算法 health 探测（可选） */
    private Boolean healthy;

    @Data
    public static class ToolSpec {
        private String name;
        private String bucket;
        private String description;
        private Map<String, Object> http;
        private Boolean sideEffect;
    }
}
