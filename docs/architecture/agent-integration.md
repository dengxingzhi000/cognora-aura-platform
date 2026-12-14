# Agent 集成设计（platform-agent BFF）

> 本文描述 `platform-agent`（:8217）如何作为企业 Agent 与浏览器 Agent 两个运行时的唯一公网入口。
> 代码：`platform/agent/`（41 个类）；两个 runtime 在独立仓库
> （`cognora-enterprise-agent`、`cognora-browser-agent`），仅通过 HTTP 契约交互。

---

## 1. 拓扑

```
Web (cognora-aura-web)
   │  JWT + 设备头
   ▼
platform-gateway :8761  （StripPrefix=/platform-agent）
   ▼
platform-agent :8217    BFF：身份解析 / 权限目录 / 审计 / 任务投影 / 幂等
   ├──▶ enterprise-agent runtime :8762   （用户委派身份，SCM 工具走该身份）
   └──▶ browser-agent runtime   :4320    （Playwright 执行，私有服务）
```

- 网关只为 `/platform-agent/**` 配了显式路由，BFF 暴露 `/api/v1/agent/**`。
- 两个 runtime 均为**私有服务**，不注册到公网入口；只有 BFF 能签名调用。
- 三个服务必须共享 `API_SECRET_INTERNAL_SERVICE`（≥32 字符），签名规则见
  [INTERNAL_SIGNATURE_CONTRACT](../security/INTERNAL_SIGNATURE_CONTRACT.md) 的 V3 一节。

## 2. 端点与控制器

| 控制器 | 职责 |
|---|---|
| `AgentController` | 主入口（对话/知识/工作流代理） |
| `AgentTaskController` | 统一任务/审批历史查询 |
| `EnterpriseToolsController` | 企业工具目录与调用代理 |
| `OpsController` | 运维动作代理（带审批） |
| `BrowserArtifactController` | 浏览器任务产物下载 |
| `WritingAssistantController` | 写作助手 |

REST 路径统一为 `/api/v1/agent/**`；每个端点按权限目录配置端点级权限，
写端点带 `@AuditLog`（权限种子：`scripts/db/seed/035_agent_permissions.sql`）。

## 3. 身份与信任链

1. `AgentIdentityResolver` 从 JWT 解析 `tenantId / userId / role`，缺租户直接拒绝。
2. 审计约束：token 的 audience 只接受 `cognora-admin`，`allow-legacy-token: false`
   （见 `platform/agent/src/main/resources/application.yml` 的 `audience` 块）。
3. 调用 runtime 时目标租户/用户/角色来自 JWT，**不允许请求体覆盖**。
4. 只有 enterprise runtime 调用会携带用户的平台 JWT 与设备头；SCM 工具使用该委派
   身份执行，从不回落到共享账号。browser runtime 不需要用户 token。

## 4. 调用契约（V3 签名）

`AgentRuntimeClient` 对每次 runtime 调用做 HMAC-SHA256-V3 签名，签名字段：

```
method, path, sortedQuery, sha256(body), timestamp, nonce, appId,
tenantId, userId, role, tokenHash, deviceId, idempotencyKey
```

- 字段按换行拼接；固定测试向量在 `RuntimeRequestSignerTest`，Python 端必须逐字节一致。
- 请求头：`X-App-Id`、`X-Timestamp`、`X-Nonce`、`X-Signature`、`X-Tenant-Id`、
  `X-User-Id`、`X-User-Role`；enterprise 另带 `X-Platform-Token`、`X-Device-Id`；
  有幂等键时带 `X-Idempotency-Key`。
- multipart 请求体无法做字符串往返，签名按**原始字节**的 SHA-256 计算。

## 5. 幂等与重试

- `IdempotencyKey` 请求头透传到 runtime；同一次业务操作的重试必须复用同一个 key 和 nonce。
- runtime 返回失败映射为 `RuntimeCallException`，BFF 统一异常体（`AgentExceptionHandler`）。

## 6. 任务投影（审计与审批）

- BFF 拥有 `db_agent` 中的 `platform_agent_task` 投影表（Flyway 历史表
  `flyway_history_agent`），由 `AgentTaskCenter / AgentTaskStore / AgentTaskTracker`
  统一记录任务与审批状态（状态枚举 `AgentTaskStatuses`，类型 `AgentTaskTypes`）。
- 该投影是 Agent 任务/审批历史的**唯一**查询出口（`AgentTaskController`）。

## 7. 配置项

| 配置 | 默认 | 说明 |
|---|---|---|
| `SERVER_PORT` | 8217 | BFF 端口 |
| `AGENT_ENTERPRISE_URL` | `http://127.0.0.1:8762` | 企业 Agent runtime |
| `AGENT_BROWSER_URL` | `http://127.0.0.1:4320` | 浏览器 Agent runtime |
| `API_SECRET_INTERNAL_SERVICE` | 无（必须注入） | 与两个 runtime 共享的签名密钥 |
| `DB_*` | localhost:5432 | `db_agent`（`stringtype=unspecified`） |

启动顺序：**基础设施 → 网关 → Auth → System → platform-agent → 两个 runtime 按需**。
runtime 未启动时 BFF 可运行，但对应端点返回 502/503（`RuntimeProxyException`）。

## 8. 运维要点

- 健康检查：`GET :8217/actuator/health`。
- 审计失败不会阻断请求，但会累计 `security_audit_delivery_failed_total`；非 0 表示审计链路断了。
- 修改签名契约（字段、顺序、编码）是破坏性变更：三个服务与两个 runtime 必须同步发布，
  并更新 `RuntimeRequestSignerTest` 的固定向量与 Python 端实现。
