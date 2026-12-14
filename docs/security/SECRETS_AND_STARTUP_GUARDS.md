# 密钥管理与启动守卫

> 平台的原则：**密钥只来自环境变量，仓库里只有占位符，占位符会阻止服务启动**。
> 本文列出关键密钥、三处启动守卫和轮换要求。相关：
> [INTERNAL_SIGNATURE_CONTRACT](INTERNAL_SIGNATURE_CONTRACT.md)。

---

## 1. 关键密钥清单

| 变量 | 用途 | 消费方 | 规则 |
|---|---|---|---|
| `JWT_SECRET` | 用户访问令牌签名 | 全部服务 + 网关 | **≥64 字节**；占位符拒绝 |
| `API_SECRET_INTERNAL_SERVICE` | 服务间 HMAC 共享密钥 | 全部服务、platform-agent、两个 runtime | **≥32 字符**；解析顺序见签名契约 §2 |
| `API_SECRET_WEB_APP` | Web 应用与网关间的签名 | 网关 / 前端对接 | 生产必须注入 |
| `IDENTITY_SIGNATURE_SECRET` | 身份相关签名的附加密钥 | 认证链路 | 生产必须注入 |
| `DB_PASSWORD` / `REDIS_PASSWORD` / `RABBITMQ_PASSWORD` | 基础设施口令 | docker-compose / 服务 | 由 `.env` 注入，不进镜像 |
| `XXLJOB_MYSQL_PASSWORD` / `GRAFANA_PASSWORD` / `NACOS_AUTH_*` | 中间件口令 | compose | 同上 |
| `AUTH_KEYSTORE_PASSWORD` / `KEYSTORE_PASSWORD` / `AUTH_TRUSTSTORE_PASSWORD` | mTLS / keystore | platform-auth / 服务间 TLS | 生产必须注入 |
| `DEEPSEEK_API_KEY` | Agent 模型调用 | enterprise runtime（BFF 不直接持有） | 只存在于 runtime 环境 |

`.env.example` 是全集参考；**任何真实值不得提交**（`.env` 在 .gitignore 内）。

## 2. 启动守卫（三道）

### 2.1 `StartupSecretValidator`（platform/common/web，所有服务）

判定规则（`cognora.security.secrets.strict` 未配置时为 auto）：

| 条件 | 行为 |
|---|---|
| 生产类 profile（`prod` / `production` / `staging` / `uat` / `kubernetes` / `k8s`），或 `strict=true` | 占位符或长度不足 → **拒绝启动** |
| 非生产 | 仅放行打包在 `application.yaml` 里的 dev 默认值（打 WARN）；**`.env.example` / k8s 清单里的占位值仍然拒绝**（它们不可能是刻意选择的本地密钥） |
| `strict=false` | 只告警（仅用于确实无法注入密钥的场景） |

注意：**不配置任何 profile 不等于"本地"**——需要显式 `strict=true` 收紧。

### 2.2 `SecurityConfigurationValidator`（platform-gateway）

网关独立的 JWT 守卫：`jwt.secret` 为占位符或短于 64 字节时，生产类 profile 直接失败。

### 2.3 `AuditWriteSecurityValidator`（platform-audit）

审计服务拒绝用空白/占位密钥启动——否则服务间写通道会被一个公开常量"保护"。

## 3. 占位符识别

`SecretPlaceholders` 维护仓库中发过的占位串（dev 默认值、`changeme`、
`change-me-to-at-least-64-...` 等）。k8s Secret 清单（`deploy/k8s/secrets.yml`）与
`.env.example` 里的值**默认全部拒绝**，这是刻意设计：忘了注入密钥必须表现为启动失败，
而不是带着公开密钥上线。

## 4. 轮换

- `JWT_SECRET`：轮换会使全部现存访问令牌失效（强制重登），安排在低峰窗口。
- `API_SECRET_INTERNAL_SERVICE`：单一共享密钥、无双密钥并行——必须**所有服务与两个
  Agent runtime 同步更新**，否则跨服务调用与审计全部 403（观察
  `security_audit_delivery_failed_total` / `security_audit_write_rejected_total`）。
- 数据库/中间件口令：改 `.env` → `docker-compose up -d` 滚动重启；PgBouncer 需同步。
