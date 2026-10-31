# ppigrf-reference · 算法 API 契约 + LC4j `@Tool` 签名（草稿）

> 对齐 `marketplace/providers/*/manifest.json`：catalog 只读元数据；安装写运行时绑定，不含密钥。  
> 计算全部在 `mag-algo-ppigrf`；`mag-agent-service` 仅 HTTP 转发。

---

## 1. 与 providers 范式对照

| providers | tools（本插件） |
|-----------|-----------------|
| `providers/<id>/manifest.json` | `tools/<id>/manifest.json` |
| `type: openai` + `baseUrl` | `type: algo-http` + `baseUrl` |
| `models[]` | `tools[]` + `endpoints[]` |
| 安装 → `model_provider` | 安装 → algo 绑定 + `agent_app.tools` 白名单 |
| Key 安装时可选写入 | Key → `MAG_ALGO_PPIGRF_KEY` / 密钥表，不进 git |

工具桶扩展（`MagAppAssemblyService` 建议）：

```
平台桶  listDevices / listMissions / getMission / prepareDispatch
知识桶  knowledgeSearch
地磁桶  geomagReferenceField / geomagGridExport   ← 本插件
MCP 桶  mcp / mcp:<name>
```

---

## 2. 算法服务 HTTP 契约

Base：`{baseUrl}`（compose 内默认 `http://mag-algo-ppigrf:8095`）  
可选头：`X-Mag-Algo-Key: <MAG_ALGO_PPIGRF_KEY>`  
统一响应包：

```json
{
  "ok": true,
  "model": "IGRF-14",
  "data": { },
  "error": null
}
```

失败：`ok=false`，HTTP 仍可用 200（便于 Tool 原样回传）或 4xx；`error.code` 取值：
`BAD_REQUEST` | `OUT_OF_RANGE` | `MODEL_UNAVAILABLE` | `UNAUTHORIZED` | `INTERNAL`

### 2.1 `POST /v1/igrf/point` — 单点参考场

**Request**

```json
{
  "lon": 121.47,
  "lat": 31.23,
  "altM": 80,
  "time": "2026-10-26T12:00:00Z"
}
```

| 字段 | 类型 | 约束 |
|------|------|------|
| lon | number | [-180, 180] |
| lat | number | [-90, 90] |
| altM | number | 海拔米，默认 0；内部转 km 调 ppigrf |
| time | string ISO-8601 | 缺省 = 服务当前 UTC |

**Response `data`**

```json
{
  "lon": 121.47,
  "lat": 31.23,
  "altM": 80,
  "time": "2026-10-26T12:00:00Z",
  "beNt": 0.0,
  "bnNt": 0.0,
  "buNt": 0.0,
  "fNt": 0.0,
  "declDeg": 0.0,
  "inclDeg": 0.0,
  "frame": "geodetic_enu"
}
```

- `be/bn/bu`：东/北/天（nT）；`fNt` 总场；`declDeg` 磁偏角；`inclDeg` 磁倾角。  
- 坐标系在文档固定，禁止 Tool 描述含糊导致前后端理解不一致。

### 2.2 `POST /v1/igrf/grid` — 网格导出

**Request**

```json
{
  "west": 121.2,
  "south": 31.0,
  "east": 121.7,
  "north": 31.4,
  "altM": 100,
  "time": "2026-10-26T12:00:00Z",
  "stepDeg": 0.05,
  "format": "geojson",
  "field": "fNt"
}
```

| 字段 | 约束 |
|------|------|
| bbox | west&lt;east, south&lt;north；跨经线暂不支持 |
| stepDeg | (0, 1]；服务端强制 `maxCells ≤ 20000`（超限 400） |
| format | `geojson` \| `czml` \| `json` |
| field | `fNt` \| `declDeg` \| `inclDeg` \| `beNt` \| `bnNt` \| `buNt` |

**Response `data`（format=geojson）**

```json
{
  "format": "geojson",
  "field": "fNt",
  "model": "IGRF-14",
  "cellCount": 1200,
  "bbox": [121.2, 31.0, 121.7, 31.4],
  "geojson": {
    "type": "FeatureCollection",
    "features": []
  },
  "stats": { "min": 0, "max": 0, "mean": 0 },
  "downloadHint": "可将 geojson 交给 /pp/gis-theme 覆盖层或 Cesium dataSource"
}
```

**Response `data`（format=czml）**：`czml` 为数组文档；体积大时改为：

```json
{
  "format": "czml",
  "url": "/v1/igrf/grid/jobs/{jobId}/download",
  "expiresAt": "..."
}
```

首期可同步返回；超过阈值阈值则异步 job（二期）。

### 2.3 `GET /health`

```json
{ "status": "UP", "model": "IGRF-14", "ppigrf": "ok" }
```

---

## 3. LC4j `@Tool` 方法签名（Java 草稿）

类建议：`org.mag.agentsvc.tools.GeomagTools`  
装配：`app.tools` 含 `geomagReferenceField` / `geomagGridExport` 时挂载（地磁桶）。

```java
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class GeomagTools {

    private final MagPpigrfClient ppigrf; // → manifest.baseUrl

    @Tool("""
        查询地球主磁场 IGRF 参考场（非设备实测）。
        输入经度、纬度、海拔米、可选 ISO 时间，返回东/北/天分量(nT)、总场、磁偏角、磁倾角。
        用于导航参考、残差解释；禁止把结果说成现场磁力仪读数。
        """)
    public Map<String, Object> geomagReferenceField(
            @P("经度，东经为正，[-180,180]") double lon,
            @P("纬度，北纬为正，[-90,90]") double lat,
            @P("海拔高度，米；地面填 0") double altM,
            @P("UTC 时间 ISO-8601，可空表示当前时刻") String timeIso
    ) { /* POST /v1/igrf/point */ }

    @Tool("""
        导出矩形范围 IGRF 参考场网格，供 Cesium/专题图渲染。
        返回 GeoJSON 或下载提示；单元格数受服务端上限约束。
        不要在对话里逐点朗读网格，只摘要 stats 并给出格式/范围。
        """)
    public Map<String, Object> geomagGridExport(
            @P("西边界经度") double west,
            @P("南边界纬度") double south,
            @P("东边界经度") double east,
            @P("北边界纬度") double north,
            @P("海拔米") double altM,
            @P("UTC ISO-8601，可空") String timeIso,
            @P("网格步长（度），如 0.05") double stepDeg,
            @P("导出格式：geojson 或 czml 或 json") String format,
            @P("场分量：fNt|declDeg|inclDeg|beNt|bnNt|buNt") String field
    ) { /* POST /v1/igrf/grid；stepDeg 默认 0.05；format 默认 geojson；field 默认 fNt */ }
}
```

红线（对齐 PlatformTools）：

- 工具 **只读**，无任务下发/写库副作用。  
- LLM **禁止编造** nT；失败返回 `error` 原文。  
- 网格超限由服务拒答，Tool 把 `OUT_OF_RANGE` 说清楚。

---

## 4. 平台侧可选封装（非 Agent）

与 `mag.product.algo.endpoint` 对齐时，可增加：

- `POST /mag/algo/igrf/point` → 反代算法服务（Sa-Token + 租户审计）  
- `POST /mag/algo/igrf/grid` → 同上；可选落对象存储后返回 URL  

Agent 既可直连算法容器（内网），也可走平台反代（统一审计）。**推荐生产走平台反代**，compose 内 Agent 用服务名。

---

## 5. 安装语义（已实现）

```
GET  /agent/v1/marketplace/tools
GET  /agent/v1/marketplace/tools/{id}
POST /agent/v1/marketplace/tools/{id}/install
     body: { "enable": true, "apiKey?": "...", "createdBy?" }

BFF（Sa-Token）：
GET/POST /mag/model/marketplace/tools[...]
POST /mag/model/tools/geomag/point|grid
```

- catalog：扫 `MAG_AGENT_MARKETPLACE_DIR/tools/*/manifest.json`，兜底 classpath  
- 安装：Redis `mag:agent:tool-market:bindings`（agent 无 MySQL）  
- `MagPpigrfClient` 优先读 Redis 绑定，再回落 env  
- 前端「模型 Provider」页展示工具市场；「应用管理」勾选地磁工具名  

---

## 6. 落地顺序

1. ~~冻结本 contract + manifest~~  
2. ~~实现 `algo/ppigrf` + compose `mag-algo-ppigrf`~~  
3. ~~`MagPpigrfClient` + `GeomagTools` + AppAssembly 地磁桶 + `/agent/v1/tools/geomag/*`~~  
4. ~~工具市场 list/install API + BFF + 前端市场卡片~~  
5. ~~`/pp/gis-theme` IGRF 专题消费 grid GeoJSON~~

### 已实现路径

| 组件 | 路径 |
|------|------|
| 算法服务 | `algo/ppigrf/`（FastAPI + ppigrf） |
| Compose | `mag-algo-ppigrf` → `:8095` |
| Agent 客户端 | `MagPpigrfClient` / `GeomagTools` |
| 工具市场 | `ToolMarketplaceCatalogService` + `/agent/v1/marketplace/tools` |
| BFF | `/mag/model/marketplace/tools` · `/mag/model/tools/geomag/*` |
| 专题页 | `/pp/gis-theme` → 专题「IGRF 参考场」 |
| 配置 | `MAG_AGENT_GEOMAG_*` / `MAG_AGENT_MARKETPLACE_DIR` |
