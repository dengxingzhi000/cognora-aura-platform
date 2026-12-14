# Cognora Aura Platform 文档中心

本目录覆盖后端平台（网关、认证、系统与业务服务）、基础设施与运维、API 契约、安全合规与历史设计记录。

## 相关仓库

| 仓库 | 范围 | 边界 |
|------|------|------|
| [cognora-aura-platform](https://github.com/dengxingzhi000/cognora-aura-platform) | Java 后端（本仓库） | 网关、认证、系统与全部业务服务、基础设施脚本、K8s/Helm、官方站点静态页 |
| [cognora-aura-web](https://github.com/dengxingzhi000/cognora-aura-web) | Next.js 16 前端 | 前端页面、UI、API 客户端；通过网关路由与 OpenAPI 文档对接 |
| [cognora-enterprise-agent](https://github.com/dengxingzhi000/cognora-enterprise-agent) | 企业 Agent 运行时 | 独立服务，仅通过 HTTP/Dubbo 契约与平台交互 |
| [cognora-browser-agent](https://github.com/dengxingzhi000/cognora-browser-agent) | 浏览器自动化 | 独立运行时，与本仓库无构建期依赖 |

前端原位于本仓库 `scm-web/`，已拆分到 `cognora-aura-web`；前端相关文档不再在本仓库维护。

---

## 推荐阅读路径

**新人上手**：`design/ARCHITECTURE.md` → 根目录 `QUICK_START.md` → `development/DEVELOPMENT_STANDARDS.md` → `multi-tenant/MULTI_TENANT_GUIDE.md`

**安全与权限**：`security/PERMISSION_RESOLUTION_CONTRACT.md`（权限解析契约）→ `security/PERMISSION_COVERAGE_MATRIX.md` → `superpowers/specs/2026-11-12-permission-catalog-gaps.md`（权限目录缺口清单，当前有效）

**接口对接**：`api/README.md`（OpenAPI 抓取方式 + 网关路由）→ `api/ecom-platform.md`（电商层手写清单）

**发布与排障**：`operations/OPERATIONS_MANUAL.md` → `operations/runbooks/`

---

## 目录导航

### 🏗️ 设计与架构 `design/`
- [微服务架构文档](design/ARCHITECTURE.md) - 架构总览、数据库思想、技术栈选型（**推荐**）
- [架构决策记录](design/ADR.md) - 重要 ADR
- [CQRS 架构设计](design/CQRS_ARCHITECTURE.md) - 系统服务 CQRS 重构与跨库查询
- [事件驱动与 Outbox](design/eventing-and-outbox.md) - Transactional Outbox、Kafka topic 约定、支付 AFTER_COMMIT 回调
- [SCM 设计方案](design/SCM_DESIGN_PLAN.md) - 平台整体业务设计
- [补货设计](design/inventory-replenishment-design.md) / [补货 MVP 计划](design/inventory-replenishment-mvp-plan.md)

### 💻 开发规范与工具 `development/`
- [开发规范](development/DEVELOPMENT_STANDARDS.md) - 编码、配置、API 约定（**必读**）
- [数据库初始化与迁移规范](development/DATABASE_MIGRATIONS.md) - 三层脚本、Flyway history 表、共享库与租户陷阱
- [测试策略总览](development/TESTING_STRATEGY.md) - 分层、契约测试清单、覆盖率门禁
- [发布与版本流程](development/RELEASE_PROCESS.md) - cut-release、tag 门禁、自动 Release Notes
- [覆盖率门槛](development/COVERAGE_GATE.md) - JaCoCo 70% 行 / 60% 分支门禁（CI 相关）
- [CQRS 监控](development/CQRS_MONITORING_QUICK_START.md)、[性能监控](development/CQRS_PERFORMANCE_MONITORING.md)（含 Grafana 看板与 Prometheus 告警配置）

### 🔧 技术规范 `technical/`
- [API 设计规范](technical/API_DESIGN.md)
- [数据库设计规范](technical/DATABASE_DESIGN.md)

### 🏢 多租户 `multi-tenant/`
- [多租户完整指南](multi-tenant/MULTI_TENANT_GUIDE.md) - 四层隔离机制（**核心**）

### 🔐 安全 `security/`
- [权限解析契约](security/PERMISSION_RESOLUTION_CONTRACT.md) - 短 Token 之后的逐请求解析与失败语义（**当前有效**）
- [内部签名契约](security/INTERNAL_SIGNATURE_CONTRACT.md) - HMAC-SHA256 家族：审计通道 / Agent V3 / 支付回调
- [密钥管理与启动守卫](security/SECRETS_AND_STARTUP_GUARDS.md) - 密钥清单、三道启动守卫、轮换
- [权限覆盖矩阵](security/PERMISSION_COVERAGE_MATRIX.md)
- [安全响应头审计](security/headers-audit.md)、[渗透测试](security/penetration-testing.md)、[minimatch 风险接受](security/MINIMATCH_RISK_ACCEPTANCE.md)

### 📡 接口文档 `api/`
- [抓取说明与网关路由](api/README.md) - `scripts/api/fetch-openapi.mjs` 生成，16 个服务的 OpenAPI JSON + 摘要
- [电商层接口清单](api/ecom-platform.md) - ecom-* 8 个服务（手写维护）

### 📖 集成与规则指南 `guides/`
- [Seata 集成](guides/SEATA_INTEGRATION_GUIDE.md)、[Seata TCC](guides/SEATA_TCC_MODE_GUIDE.md)、[分布式事务示例](guides/DISTRIBUTED_TRANSACTION_EXAMPLE.md)
- [XXL-Job 集成](guides/XXL_JOB_INTEGRATION_GUIDE.md)、[Elasticsearch 集成](guides/ELASTICSEARCH_INTEGRATION_GUIDE.md)
- [读写分离](guides/READ_WRITE_SEPARATION_GUIDE.md)、[负载均衡](guides/LOAD_BALANCER_GUIDE.md)
- 财务规则：[坏账核销](guides/FINANCE_BAD_DEBT_WRITE_OFF_RULES.md)、[期间关账](guides/FINANCE_PERIOD_CLOSE_RULES.md)、[税率](guides/FINANCE_TAX_RATE_RULES.md)

### 📦 运维 `operations/`
- [运维手册](operations/OPERATIONS_MANUAL.md)
- [部署指南](operations/DEPLOYMENT_GUIDE.md) - docker-compose / K8s / Helm / ArgoCD 全流程
- 专题：[告警](operations/ALERTING.md)、[SLO](operations/SLO.md)、[灾备](operations/DISASTER_RECOVERY.md)、[多可用区](operations/MULTI_AZ.md)、[服务网格](operations/SERVICE_MESH.md)、[只读副本](operations/READ_REPLICAS.md)、[WAF](operations/WAF.md)、[审计历史与保留](operations/AUDIT_HISTORY_AND_RETENTION.md)、[SonarCloud](operations/SONARCLOUD.md)、[电商部署](operations/ECOM_DEPLOYMENT_NOTES.md)、[网关前缀别名迁移](operations/GATEWAY_PREFIX_ALIAS_MIGRATION.md)、[向量/OTel 基础设施](operations/INFRA_VECTOR_OTEL_NOTES.md)
- [Runbooks](operations/runbooks/) - 数据库故障切换、Redis 故障切换、发布回滚、事件响应

### 🧭 架构与集成 `architecture/`
- [Agent 集成设计](architecture/agent-integration.md) - platform-agent BFF、两个 runtime、V3 契约、任务投影
- [决策矩阵系统](architecture/decision-matrix-system.md) - Decision Matrix Hub（extends Decision Engine v2.1）
- [电商生态规划](architecture/ecommerce-ecosystem-planning.md) - 三年演进路线（2026-06 战略文档）

### 📦 产品 `product/`
- [产品需求文档](product/PRD.md)
- [产品定位收敛（P2-1）](product/POSITIONING_DECISION.md) - **状态：未裁决**，裁决前工程约束见文内 §4

### 其他
- `compliance/` - [GDPR](compliance/gdpr-checklist.md)、[SOC2](compliance/soc2-checklist.md) 清单
- `data/` - [数据字典](data/data-dictionary.md)（由 `scripts/db` 与各服务 Flyway 脚本自动生成，187 张表）
- `project-management/` - [性能基准](project-management/PERFORMANCE_BENCHMARK.md)
- `official-site/` - 官网静态页（GitHub Pages 部署，见 `.github/workflows/deploy-gh-pages.yml`）
- `archived/` - 已归档文档
- `mojibake-report.md` - 已知问题：Java 注释乱码文件清单（当前 194 个文件，**不要尝试自动修复**，见 AGENTS.md）

### 📚 历史计划与设计记录 `superpowers/`
`plans/`（41 个）与 `specs/`（16 个）是按日期命名的实施计划与设计记录存档。除 `specs/2026-11-12-*` 外均为**历史记录**，不代表当前代码现状，排查问题时以 AGENTS.md 与代码为准。

---

## 文档维护约定

1. 新增文档放到对应分类目录，并在本页登记；分类不存在时先扩展本节结构。
2. 历史计划/设计记录保留在 `superpowers/`，已确认无参考价值的删除前先在提交信息中说明。
3. 前端/官网设计文档归属 `cognora-aura-web` 仓库，不在本目录维护。
4. 修改文档时同步更新文内的"最后更新"日期。

---

**最后更新**: 2026-12-14
**维护团队**: Cognora Aura Platform Team
