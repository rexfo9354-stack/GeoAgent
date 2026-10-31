# GEOMAG LAB · IGRF-14 落地说明与业务集成可行性

## 本轮交付

- 计算引擎：[`web/src/lib/geomag/`](../web/src/lib/geomag/)（系数来自 NOAA/IAGA `igrf14coeffs.txt`，历元 2025.0 + SV）
- 实验室页：[`/pp/geomag-lab`](../web/src/views/geomag-lab/index.vue) → `public/pp/geomag_lab.html` + `public/pp/geomag/*`
- 验收：`npm test -- src/lib/geomag/igrf-validation.spec.ts`

### 系数溯源（NOAA 直连）

- 官方 URL：<https://www.ngdc.noaa.gov/IAGA/vmod/coeffs/igrf14coeffs.txt>
- 拉取脚本：`node scripts/fetch-igrf14-coeffs.mjs`（失败时回退 Zenodo 同表）
- 生成：`node scripts/gen-igrf14-coeffs.mjs` → `igrf14-coefficients.ts`
- 本地文件 SHA-256：`FE40DB778D63A7C50F467ABDBD9869EE64F4F60E3E8DD9498E74CA8282D016AA`（199 行 / 20466 bytes）

偶极/异常模式仍为演示预览；**IGRF-14 模式数值面板为真实球谐结果**。三维磁力线在 IGRF 模式下标注为偶极预览。

## 合肥 IGRF 网格（IAGA 接线）

- 静态资产：`public/pp/geomag/hefei_igrf14_grid.csv`（由 `参考资料/IAGA` 流水线生成；`sync-geomag.mjs` 构建时自动拷贝）
- 入口：`/pp/geomag-lab` 工具条「加载合肥 IGRF 网格」，或实验室左侧「加载合肥 IGRF-14（1 km）」
- 行为：iframe `postMessage({ type: 'load-igrf-grid' })` → 按 `F_nT` 着色上球，相机框到合肥；图层可关「合肥 IGRF 网格上球」
- 含义：`data_type=model` 主场网格，**不是**地壳异常 / 实测

## 推进状态（建议优先级落地）

1. **对照加固**：8 点冻结回归表 + WMM2025 族内 |ΔF|&lt;20 nT（`igrf14-reference-points.ts`）
2. **CSV + ΔT**：`anomaly.ts` 解析 CSV → IGRF 主场改正 → 导出；实验室「实测改正」面板
3. **业务只读**：`/pp/geomag-lab` 工具条拉取 `/mag/stream/mag-frames/magnetic` 对齐帧，postMessage 进实验室
4. **合肥网格**：已接线静态 CSV 上球（见上）
5. **产线挂钩（轻量）**：公式页 M02/M03/M05/O02 标为「部分字段」；磁图生产已有入口。完整 `prod_job.main_field` stage **尚未改后端**

## 业务 / 数据集成可行性（摘要）

| 层级 | 与 mag-stack | 可行性 | 下一步 |
|------|--------------|--------|--------|
| IGRF-14 主场 | 无表依赖；可挂 `algo_task` / 产线「主场改正」 | **高** | 同源库供 Java/Python 或前端改正 |
| 实测 CSV/校准 | 可读 `mag_raw`/`imu_gnss`/`calib_coeff`；缺导入 API 与坐标系元数据 | **中高读 / 中写** | 实验室 CSV → 可选拉任务序列 → 再写入 |
| 地质反演 | 需 Python worker；不宜污染 `mag_map_product` SM-3 | **短期低** | 偶极正演前端验证 → 后端优化 → 实验表 |

`mag_raw` 未声明 NED/ENU：与 IGRF 输出比对方前必须补坐标系约定。
