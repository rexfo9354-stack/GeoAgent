package org.mag.gateway.marketplace;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * marketplace/providers/&lt;id&gt;/manifest.json
 */
@Data
public class MarketplaceManifest {

    private String id;
    private String name;
    private String vendor;
    /** openai | openai-compat → 落库 type=openai */
    private String type = "openai";
    private String baseUrl;
    private String defaultModel;
    private List<String> models = new ArrayList<>();
    private Integer timeoutSeconds = 60;
    private List<String> capabilities = new ArrayList<>();
    private String description;
    private String docsUrl;
    private String icon;
    private Integer sort = 100;

    /** 运行时填充：是否已写入 model_provider */
    private Boolean installed;
    private Boolean enabled;
}
