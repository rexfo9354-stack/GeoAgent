# 账户体系设计（六类账户矩阵）

> 版本：2026-11-04 · 适用：mag-stack 双栈（Windows 8443 / WSL 18443）
> 落地补丁：`sql/identity/patch-account-taxonomy.sql`（幂等，两栈已应用）
> 关联需求：R4 数据权限（部门维度）、R6 多租户行级隔离（租户维度）

## 1. 设计总览

系统账户按 **主体性质** 分为人工账户与机器账户两大类，共 **6 种账户形态**。
人工账户由三重控制叠加约束：**RBAC 菜单/操作权限（sys_role）× 数据范围（data_scope）× 租户行级隔离（tenant_id）**。

```
人工账户 ──┬─ ①超级管理员 superadmin   data_scope=1（全部数据）+ 跨租户切换
           ├─ ②租户管理员 tenant_admin data_scope=4（本部门及以下）+ 锁定本租户
           ├─ ③部门级用户 test1        data_scope=4（本部门及以下）+ 锁定本租户
           └─ ④本人级用户 test2        data_scope=5（仅本人）      + 锁定本租户
机器账户 ──┬─ ⑤API 客户端   mag_api_client（client_id/secret + scopes + 限速）
           ├─ ⑥设备账户     device_cert + MQTT 凭证（只上报/受控）
           └─ ⑦内部服务账户 DB 域账号 + 服务密钥 + 内部查询口（平台侧，不出库不出网）
```

> 注：租户管理员与部门级用户同档 data_scope，差异在**职责面**（菜单授权）与**租户归属**；
> 机器侧三类合称"机器账户"，其中内部服务账户属于平台基础设施，不对外暴露。

## 2. 六类账户矩阵

| # | 账户类型 | role_key / 载体 | 数据范围 | 菜单/权限面 | 租户约束 | 现有账号 |
|---|---|---|---|---|---|---|
| 1 | 超级管理员 | `superadmin` | 全部数据（1） | 平台治理 + 全业务 | 可跨租户切换（V6） | `admin`（租户1） |
| 2 | 租户管理员 | `tenant_admin` | 本部门及以下（4） | 业务面（地磁平台/我的任务/AI会话，105 菜单）+ 租户内身份管理（用户/部门/岗位/公告/文件）；**不含**平台治理面 | 锁定本租户（V5 拒绝切换） | `tenantb`（租户2） |
| 3 | 部门级用户 | `test1` | 本部门及以下（4） | 业务面 | 锁定本租户 | `test`（租户1） |
| 4 | 本人级用户 | `test2` | 仅本人（5） | 业务面（收窄） | 锁定本租户 | `test1`（租户1） |
| 5 | API 客户端 | `mag_api_client` 表 | scopes 声明（`mag:read,mag:write`）+ 限速 600rpm + 有效期 | OpenAPI HMAC 签名通道（`MagOpenApiAuthService`，±5min 时钟偏斜） | 按注册租户（tenant_id 列） | `mag-demo-client` |
| 6 | 设备账户 | `device_cert` 证书 + MQTT 凭证 | 仅本设备遥测/指令通道 | Go 网关（`device-gateway`）MQTT 接入 | 设备归属租户（device.tenant_id） | 12 台在册设备 |
| — | 内部服务账户 | DB 域账号（`mag_*_w`/`mag_migrator`）+ 服务密钥（`MAG_KNOWLEDGE_KEY` 等）+ `DomainReadClient` 内部查询口 | 按域隔离 | 仅服务间内网 | 平台级（tenant_id=0 语义） | 各服务实例 |

## 3. 职责边界（设计约束）

1. **最小权限**：Agent/智能体不持有业务库账号，全部业务事实经 `/mag/agent/tools/**` 工具通道（01-SYSTEM-ARCHITECTURE §约束）。
2. **租户管理员不含平台治理面**：角色/菜单/字典/参数/客户端/监控/工作流管理/租户管理（`mag:tenant:*`）均为平台级，仅超管可见。
3. **租户内身份管理受 R6 约束**：租户管理员可管理本租户用户/部门/岗位（`sys_user` 等系统表被租户行级拦截器自动过滤），天然无法越权他租户。
4. **API 客户端 scopes**：当前为声明式存储（签名鉴权已强制，scopes 逐端点强制为演进项）；新增客户端必须显式声明 scopes 与 `expire_at`。
5. **设备账户不等于用户**：设备不在 `sys_user` 内，凭证书+MQTT 凭证接入，无业务 API 权限；业务面数据挂 `device.tenant_id`。
6. **跨域读只走内部查询口**：服务间禁止直连他域库账号（02-DOMAIN-DESIGN §库账号切换）。

## 4. 变更记录

| 日期 | 变更 | 补丁/验证 |
|---|---|---|
| 2026-10-22 | R4/R6 租户业务化试点：`pilot-b` 租户 + `tenantb` 账号（临时挂 test1 角色） | `patch-tenant-pilot.sql`、`verify_multi_tenant.py` 11/11 |
| 2026-11-04 | **六类账户设计落地**：新增 `tenant_admin` 租户管理员角色（105 菜单），`tenantb` 改绑；两栈应用 | `patch-account-taxonomy.sql`；登录冒烟 + V5 跨租户拒绝复验通过 |
| 2026-11-04 | **修复「本人级用户」切换后跳 403**：`test2` 角色此前只挂 13 个 demo 菜单，无任何 `/pp` 业务菜单 → 前端 `collectBusinessPaths()` 得空集 → `firstAllowedPath()` 为 null → 路由守卫 `next('/403')`。补授「地磁平台 / 我的任务 / AI会话」三棵子树（13 → 42 菜单），数据面仍由 `data_scope=5` + 租户隔离约束 | `patch-self-level-menu.sql`；两栈 `getRouters` 复验含 pp 22 子节点，`/mag/dashboard/situation` 200 |
| 2026-11-04 | **按钮级权限落地（前端接线 + 越界授权收回）**：① 新增 `v-has-perm` 全局指令（无权限直接移除 DOM，后端 403 兜底），管理台 15 页约 40 处按钮/行内操作全部绑定既有权限点；② 补建 `system:tenant:*` 权限点入库（此前 Controller 有注解但 sys_menu 无记录，无法分配）；③ 收回越界授权：`tenant_admin` 62 菜单/17 写点（仅剩租户内身份管理 user/dept/post/notice/oss），`test1` 部门级 44 菜单（system 面清零）；④ 修复 `patch-account-taxonomy.sql` 以「系统管理」目录递归授权导致治理面整体越界的缺陷（改为枚举子树根 + 目录单授） | `patch-tenant-menu.sql`、`patch-role-scope-tighten.sql`（两栈已执行，授权表备份 `backup_sys_role_menu_*.sql`）；Playwright 实测：超管见「新增/删除/修改/重置密码」，仅读授权账户只见「刷新」；vitest 14/14 |
