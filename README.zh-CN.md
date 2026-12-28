<div align="center">

**English** · [简体中文](./README.zh-CN.md)

# Cognora Aura Platform

### 面向高并发电商场景的云原生供应链中台。

**28 个后端服务。一台笔记本。真实的分布式事务、Redis 热路径库存、
完整的电商业务层，以及一套 Next.js 控制台。**

[![Build](https://img.shields.io/github/actions/workflow/status/dengxingzhi000/cognora-aura-platform/maven-build.yml?branch=master&style=flat-square&logo=github&label=build)](https://github.com/dengxingzhi000/cognora-aura-platform/actions)
[![Stars](https://img.shields.io/github/stars/dengxingzhi000/cognora-aura-platform?color=ffcb47&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/stargazers)
[![Forks](https://img.shields.io/github/forks/dengxingzhi000/cognora-aura-platform?color=8ae8ff&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/network/members)
[![Issues](https://img.shields.io/github/issues/dengxingzhi000/cognora-aura-platform?color=ff80eb&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/issues)
[![Services](https://img.shields.io/badge/services-28-blue?style=flat-square)](#模块)
[![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white&style=flat-square)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F?logo=springboot&logoColor=white&style=flat-square)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue?style=flat-square)](./LICENSE)

**[文档](#文档) · [架构](#架构) · [覆盖场景](#平台覆盖场景) · [指南](#文档)**

[快速开始](#快速开始) · [项目亮点](#项目亮点) · [技术栈](#技术栈) · [架构](#架构) · [覆盖场景](#平台覆盖场景) · [模块](#模块) · [架构模式](#关键架构模式) · [部署](#kubernetes-部署) · [运维](#运维) · [FAQ](#faq) · [文档](#文档)

<code>docker-compose up -d && PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 ./scripts/db/init-all-databases.sh</code>

</div>

> [!NOTE]
> 本文件早期版本列出的端口冲突（`platform-message` ↔ `platform-approval` 的 8209、
> `schema-registry` ↔ `platform-system` 的 8081、Grafana 与 Next.js 开发服务器的 3000，
> 以及 `alertmanager` 与 Kafka 的 9093）**均已在配置中修复**，不再需要手工覆盖 ——
> 端口表见[模块](#模块)。`scripts/ci/check_port_conflicts.py` 会在引入新冲突时让构建失败。

---

## 相关仓库

平台按层拆分为多个仓库，各自独立版本化与部署：

| 仓库 | 职责 | 边界 |
|------|------|------|
| [`cognora-aura-platform`](https://github.com/dengxingzhi000/cognora-aura-platform) | Java 后端（本仓库） | 网关、认证、系统、业务服务与 Agent BFF，基础设施脚本，K8s/Helm |
| [`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web) | Next.js 16 控制台 | 拥有 `src/`、UI 与 API 客户端；消费本仓库的网关路由与 OpenAPI 文档 |
| [`cognora-enterprise-agent`](https://github.com/dengxingzhi000/cognora-enterprise-agent) | 企业级 Agent 运行时 | 独立服务，仅通过 HTTP/Dubbo 契约与本平台交互 |
| [`cognora-browser-agent`](https://github.com/dengxingzhi000/cognora-browser-agent) | 浏览器自动化 | 独立运行时，与本仓库无构建期依赖 |

前端此前位于本仓库的 `scm-web/`，在 `cognora-aura-web` 发布 v0.3.0（CI 绿 + 镜像构建完成）后已删除。

---

做供应链软件意味着要在无法共享事务的系统之间协调库存、订单、供应商、仓储、
承运商与资金。而在秒杀流量下把这些做对、并证明它是对的，是其中最贵的部分。

Cognora Aura Platform 是一份可运行的参考实现。API 网关背后是 28 个可独立部署的后端服务，
真正扛得住生产流量的模式已经接好：Redis Lua 原子扣减库存、Seata AT 保证跨服务一致性、
`@Master`/`@Slave` 读写分离、枚举驱动的订单状态流转、按租户路由的数据源，
以及把跨库读从写路径上剥离出去的 CQRS 拆分。

同一套网关、多租户隔离、权限目录与审计链路同样覆盖电商层 —— 商城、会员、营销、
支付、订单中心、履约、搜索、分析与直播间。

全部可在本地跑起来。`docker-compose up -d`、初始化数据库、构建、启动各服务，前端即可在
3000 端口访问，无需任何云账号或付费依赖。

## 快速开始

> [!NOTE]
> **启动顺序有讲究。** 基础设施 → 网关 → 认证 → 系统 → 业务服务。Nacos 未就绪前
> 网关无法正确路由；`platform-system` 未启动前，业务服务解析不到权限相关的 Dubbo 调用。

### 环境依赖

- **JDK 21** —— 热路径依赖虚拟线程
- **Maven 3.10.3+**
- **Node.js 22+**（前端独立仓库 `cognora-aura-web`）
- **Docker & Docker Compose**

每个组件都提供可用的本地默认值，无需外部账号、云凭证或付费服务。可选覆盖项见
[环境变量](#环境变量)。

### 1. 启动基础设施

```bash
docker-compose up -d

# 可选 profile —— 先完成第 3 步构建
docker-compose --profile core up -d              # 核心服务容器（18 个）
docker-compose --profile ecommerce up -d         # 电商服务（9 个，含 ecom-live）
docker-compose --profile agent up -d --build     # Agent BFF + 运行时（独立仓库）
```

> [!NOTE]
> 默认 profile 只启动基础设施 —— 25 个容器（Nacos、PostgreSQL、Redis、Kafka、RabbitMQ、
> Elasticsearch、Seata、XXL-Job、Sentinel、Prometheus/Grafana、SkyWalking、
> PgBouncer、schema-registry 与 ClickHouse）。`core`（18）、`ecommerce`（9）、
> `agent`（3）与 `maintenance`（1）profile 用于按需启动服务容器；核心服务也可以直接以
> 本地 JVM 进程运行（第 4 步）。`core`、`ecommerce` 与 `agent` profile 需要在 `.env` 中提供
> `JWT_SECRET`（≥ 64 字符）与 `API_SECRET_INTERNAL_SERVICE`（≥ 32 字符）；
> 参考 `.env.example`。

### 2. 初始化数据库

```bash
# Windows
set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat

# Linux/Mac
export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && ./scripts/db/init-all-databases.sh

# 可选：为 UI 页面写入固定 UUID 的演示数据（可重复执行）
# Windows
set PGPASSWORD=admin123 && cd scripts\db\seed && seed-all.bat
# Linux/Mac
export PGPASSWORD=admin123 && cd scripts/db/seed && ./seed-all.sh
```

> [!WARNING]
> Windows 的 `init-all-databases.bat` 不会对 `db_order`、`db_inventory`、
> `db_warehouse`、`db_logistics`、`db_supplier`、`db_audit` 应用
> `028_add_tenant_id_columns.sql`。seed 脚本只会给它涉及的表补 `tenant_id`/`deleted`；
> 启动服务前请手工应用 `028`（或在 WSL/Git Bash 下使用 `.sh`），否则读取会报
> `column "tenant_id" does not exist`。

> [!NOTE]
> seed 目录里 `037`–`042` 是电商层演示数据（会员、商城、营销、支付、订单中心、履约），
> 按服务实际使用的库分别写入 `db_user` / `db_order` / `db_promotion` / `db_finance` /
> `db_warehouse`；`036_ecom_admin_permissions.sql` 登记电商管理端端点的权限码。
> 六个脚本都使用固定 ID 与「先删后插」，可重复执行。

### 3. 构建

```bash
# 先安装内部 BOM（每次克隆只需一次）
mvn install -DskipTests -f bom/pom.xml

# 全量构建
mvn clean install -DskipTests -f com.scm.parent/pom.xml

# 单模块构建（-pl 路径相对于 com.scm.parent/）
mvn clean package -pl ../scm/order/service -am -f com.scm.parent/pom.xml
```

> [!NOTE]
> **仓库根目录没有 `pom.xml`。** 每条 Maven 命令都需要 `-f com.scm.parent/pom.xml`，
> 父 POM 通过 `../platform`、`../scm`、`../ecom`、`../lms` 相对路径引用各模块。
> 漏掉这个参数是这里最常见的构建错误；跳过 `bom` 安装则会让全新克隆的依赖解析失败。

### 4. 启动服务

```bash
# 网关（必须最先启动）
cd platform/gateway && mvn spring-boot:run

# 认证（HTTPS）
cd platform/auth && mvn spring-boot:run

# 系统
cd platform/system/service && mvn spring-boot:run

# 业务服务（任意顺序）
cd platform/product/service && mvn spring-boot:run
cd platform/inventory/service && mvn spring-boot:run
cd scm/order/service && mvn spring-boot:run

# Agent BFF（可选；需要 8762/4320 上的企业/浏览器 Agent 运行时）
cd platform/agent && mvn spring-boot:run
```

### 5. 前端（独立仓库）

```bash
git clone https://github.com/dengxingzhi000/cognora-aura-web.git
cd cognora-aura-web
npm ci
npm run dev
```

前端是 `@cognora/aura-web` npm 包，已拆分到独立仓库
[`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web)，
默认运行在 **http://localhost:3000**，内置 zh-CN 与 en-US 国际化。
本仓库只保留后端契约与网关路由。

路由均带语言前缀 —— `/{locale}/login`、`/{locale}/dashboard` 等，`locale` 为
`zh-CN` 或 `en-US`。

| 路由                   | 页面                         |
| ---------------------- | ---------------------------- |
| `/{locale}/login`      | 登录与认证                   |
| `/{locale}/dashboard`  | 数据看板                     |
| `/{locale}/product`    | 商品目录管理                 |
| `/{locale}/order`      | 订单生命周期管理             |
| `/{locale}/inventory`  | 库存与预警                   |
| `/{locale}/system/*`   | 系统设置（用户、角色、权限） |

### 访问入口

| 服务            | URL                                 |
| --------------- | ----------------------------------- |
| 前端            | http://localhost:3000               |
| API 网关        | http://localhost:8761               |
| Agent BFF       | http://localhost:8217               |
| Nacos 控制台    | http://localhost:8848/nacos         |
| Sentinel 控制台 | http://localhost:8858               |
| XXL-Job Admin   | http://localhost:8088/              |
| Prometheus      | http://localhost:9090               |
| Grafana         | http://localhost:13000              |

### 环境变量

每个变量都有本地开发默认值，开箱即用。通过 shell 或 `.env` 文件（**勿提交**）覆盖：

| 变量                                | 默认值               | 说明                                                       |
| ----------------------------------- | -------------------- | ---------------------------------------------------------- |
| `JWT_SECRET`                        | dev 占位符           | JWT 签名密钥 —— **必须 ≥ 512 位（64 字节）**；生产环境必填 |
| `NACOS_SERVER`                      | `localhost:8848`     | Nacos 配置/注册中心地址                                    |
| `NACOS_USERNAME` / `NACOS_PASSWORD` | `nacos` / `nacos`    | Nacos 认证凭据                                             |
| `DB_HOST` / `DB_PORT`               | `localhost` / `5432` | PostgreSQL 主机 / 端口                                     |
| `DB_USERNAME` / `DB_PASSWORD`       | `admin` / `changeme` | PostgreSQL 凭据                                            |
| `REDIS_HOST` / `REDIS_PORT`         | `localhost` / `6379` | Redis 主机 / 端口                                          |
| `REDIS_PASSWORD`                    | `changeme`           | Redis 密码                                                 |
| `SEATA_SERVER_ADDR`                 | `127.0.0.1:8091`     | Seata 服务地址                                             |
| `API_SECRET_INTERNAL_SERVICE`       | dev 占位符           | 审计写入与内部服务调用的共享 HMAC 密钥（≥ 32 字符）        |
| `API_SECRET_WEB_APP`                | 空                   | Web 应用的按应用签名密钥                                   |

> [!WARNING]
> **签入仓库的凭据均为占位符。** `docker-compose.yml`、Helm `values*.yaml`、
> `deploy/k8s/secrets.yml` 中都是 `changeme` 一类的默认值。除笔记本之外的任何部署，
> 都必须先通过环境变量或密钥管理系统设置真实值。另请注意，数据库初始化脚本使用的默认
> 凭据（`admin` / `admin123`）与 `.env.example` 中的 `changeme` 占位符并不一致 —— 以脚本为准。

## 项目亮点

| 图标 | 特性             | 说明                                                                      |
| ---- | ---------------- | ------------------------------------------------------------------------- |
| 🏗️   | **微服务架构**   | 28 个可独立部署服务，含 API 网关、服务发现与配置中心                      |
| 🔐   | **企业级安全**   | OAuth2 + JWT + WebAuthn 无密码登录，RBAC 细粒度数据权限控制               |
| 💰   | **分布式事务**   | Seata AT/TCC/Saga 多种模式保障跨服务数据一致性                            |
| ⚡   | **高性能**       | Redis Lua 原子库存扣减、读写分离、分区表                                  |
| 🔍   | **全文搜索**     | Elasticsearch 检索能力，通过 Debezium 读取 PostgreSQL WAL 实现近实时同步 |
| 🧠   | **决策引擎**     | 电商决策矩阵，支持智能定价、库存预测、A/B 测试                            |
| 🎥   | **直播电商**     | 直播间、商品挂载、聊天、虚拟礼物、通过支付回调打赏以及评价审核            |
| 🤖   | **Agent 网关**   | 面向企业/浏览器 AI 运行时的认证与租户感知 BFF                            |
| 📊   | **可观测性**     | Sentinel 熔断、SkyWalking 链路追踪、Prometheus 指标、Grafana 看板         |
| 🏢   | **多租户**       | 租户隔离、动态数据源路由、可配置特性开关                                  |
| 🖥️   | **现代化前端**   | Next.js 16 App Router、shadcn/ui、Zustand、TanStack Query（独立仓库）     |
| 📦   | **领域驱动设计** | 清晰的 CQRS 分离、聚合根、通过 Kafka/RabbitMQ 传递领域事件                |
| ☸️   | **云原生**       | 核心与电商层的 Kubernetes 清单、Helm Chart、ArgoCD GitOps、灰度发布（auth） |

## 技术栈

| 层级        | 组件                                                                                              |
| ----------- | ------------------------------------------------------------------------------------------------- |
| **后端**    | Java 21（虚拟线程）、Spring Boot 4.2.1、Spring Cloud 2026.0.1、Jackson 3                         |
| **Alibaba** | Spring Cloud Alibaba 2025.1.0.0（Nacos、Sentinel、Seata）                                         |
| **数据库**  | PostgreSQL 18、MyBatis-Plus 3.5.19、Flyway 13.15.0                                                |
| **缓存**    | Redis 8（分布式缓存，Lua 脚本实现原子操作）                                                       |
| **搜索**    | Elasticsearch 9.5.5、Debezium（PostgreSQL WAL CDC）                                               |
| **消息**    | Kafka（事件流）、RabbitMQ 4.4（可靠队列）                                                         |
| **RPC**     | Apache Dubbo 3.3.7（内部服务调用）                                                                |
| **调度**    | XXL-Job 3.5.0（分布式任务调度）                                                                   |
| **监控**    | Sentinel、SkyWalking 10.4.0（OAP）、Micrometer + Prometheus                                       |
| **前端**    | Next.js 16（App Router）、React 19、shadcn/ui、Zustand 5、TanStack Query 5、ECharts、next-intl   |
| **DevOps**  | Docker、Kubernetes、Helm、ArgoCD、GitHub Actions、SonarCloud、OWASP                               |
| **测试**    | JUnit 5、Mockito、Testcontainers 2、k6 压测、Playwright E2E                                      |

## 架构

```
   ┌────────────────────┐
   │  前端              │
   │  cognora-aura-web  │
   └────────┬───────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  API 网关                                                    │
   │  platform-gateway                                            │
   │  :8761                                                       │
   └────────┬─────────────────────────────────────────────────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  供应链核心层 — Dubbo RPC 经 Nacos 注册中心                  │
   │  auth :8106 · system :8081 · file :8214 · product :8201      │
   │  inventory :8202 · order :8203 · warehouse :8204             │
   │  logistics :8205 · supplier :8206 · purchase :8207           │
   │  finance :8208 · message :8215 · approval :8209              │
   │  audit :8210 · notify :8211 · tenant :8212 · document :8213  │
   └────────┬─────────────────────────────────────────────────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  电商业务层                                                  │
   │  mall :8301 · member :8302 · promotion :8303                 │
   │  payment :8304 · order-center :8305 · fulfillment :8306      │
   │  search :8307 · analytics :8308 · live :8309                 │
   └──────────────────────────────────────────────────────────────┘
```

`platform-agent`（:8217）位于核心层旁，是企业级 Agent 与浏览器 Agent 运行时的
认证、租户感知 BFF。网关将 `/platform-agent/**` 去掉前缀后转发给它，它对外暴露
`/api/v1/agent/**`；它不是 Dubbo 提供方。

多数服务独占自己的 PostgreSQL 数据库（`db_order`、`db_inventory`、`db_product` 等）；
电商层则复用已有数据库（`ecom-member` → `db_user`、`ecom-payment` → `db_finance`、
`ecom-mall`、`ecom-order-center` 与 `ecom-live` → `db_order`、`ecom-fulfillment` →
`db_warehouse`），而 `ecom-promotion` 使用 `db_promotion`、`ecom-analytics` 使用
`db_analytics`、`ecom-search` 仅依赖 Elasticsearch。代码库中不存在任何跨库 JOIN ——
跨库读取隔离在各服务自己的查询类中（例如 `platform-system` 的
`*CrossDatabaseQueryService`），跨库写入则由 `@GlobalTransactional` 包裹，
交由 Seata 回滚。

## 平台覆盖场景

下表所列场景均由对应服务实现。右列给出的是真正约束设计的因素，而非仅仅列出配置。

| 场景         | 平台提供的能力                                            | 涉及服务与约束                                                                            |
| ------------ | --------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| 秒杀下单     | 活动定价、库存预占与 900 秒自动释放、高并发下的原子扣减   | `promotion` 8303、`inventory` 8202、`order` 8203 —— 热路径只走 Redis Lua，不查 PostgreSQL |
| 订单生命周期 | 枚举驱动的状态机、事件溯源的状态历史、按请求 ID 幂等创建  | `order` 8203 —— 流转由 `OrderStatus.canTransitionTo()` 强制校验                           |
| 分布式一致性 | 订单 → 库存 → 支付跨库单事务，失败时补偿回滚              | `@GlobalTransactional`；每个数据库都需要 `undo_log` 表                                    |
| 多租户 SaaS  | 按上下文动态路由数据源、租户级特性开关、数据行按租户隔离  | `@DS("user" \| "org" \| …)`、`TenantContextHolder`；所有表必须有 `tenant_id`，由 CI 强制  |
| 采购到收货   | RFQ → 报价 → 合同 → 采购单 → 到货接收                     | `purchase` 8207、`supplier` 8206、`warehouse` 8204                                        |
| 仓储作业     | 出入库、波次拣货、库位管理                                | `warehouse` 8204                                                                          |
| 物流跟踪     | 运单创建、承运商接入、路径优化、配送跟踪                  | `logistics` 8205、`fulfillment` 8306                                                      |
| 支付与结算   | 支付单、退款、对账、开票                                  | `payment` 8304、`finance` 8208                                                            |
| 审批与审计   | 可配置审批链、操作日志、敏感操作追踪                      | `approval` 8209、`audit` 8210                                                             |
| 商品检索     | 由 PostgreSQL WAL 捕获而非应用写入保持同步的 Elasticsearch 全文检索 | `search` 8307、Debezium → Elasticsearch                                                    |
| 数据分析     | ClickHouse OLAP + PostgreSQL 元数据 + Kafka ODS 接入      | `analytics` 8308 —— ClickHouse 8123                                                       |
| 直播电商     | 直播间与商品挂载、聊天、虚拟礼物、通过支付回调打赏、评价审核 | `ecom-live` 8309 —— 复用 `db_order`，独立 `flyway_history_live` 迁移历史                 |
| 身份与权限   | OAuth2 + JWT + WebAuthn 无密码登录、带行级数据范围的 RBAC | `auth` 8106、`system` 8081                                                                |
| 文档生命周期 | DOCX 模板渲染并留审计痕迹，字节存储代理至文件服务         | `document` 8213 → `file` 8214                                                             |
| AI Agent 运维 | 解析租户/用户/角色，执行权限校验与审计注解，统一任务历史  | `platform-agent` 8217 —— 以 HMAC-SHA256-V3 调用私有的企业（8762）与浏览器（4320）运行时    |

> [!NOTE]
> 决策引擎（`platform/common/decision-engine`、`platform/common/decision-matrix`）是一个
> **公共库**，不是独立部署的服务。它由 `promotion`、`order`、`analytics` 引用，
> 自身不监听端口。

## 模块

> [!NOTE]
> **8201–8215** 端口区间为供应链核心（Compose `core` profile 将 `platform-message` 覆盖为 **8216**），
> `platform-agent` 使用 **8217**；**8301–8309** 区间为电商业务层。`platform-tenant` 监听 **8212**，
> 其按数据库路由的开关与 HTTP 端口无关。业务服务采用 **api / service 拆分** —— `api/` 承载
> Dubbo RPC 接口与 DTO，`service/` 为可部署的 Spring Boot 工程。
> `platform-gateway`、`platform-auth`、`platform-agent` 与 `ecom-live` 为单模块；
> `platform-system` 只暴露 `service/` 子模块（没有 `api/`），`lms/tms` 采用常规的
> `api/` + `service/` 结构，`platform/common` 下的模块均为公共库。

| 模块                            | 端口   | 描述                                                                                     |
| ------------------------------- | ------ | ---------------------------------------------------------------------------------------- |
| `cognora-aura-web`（独立仓库）  | 3000   | 前端 —— Next.js 16、shadcn/ui、Zustand、TanStack Query                                   |
| `platform-gateway`              | 8761   | API 网关 —— 路由、限流、横切关注点                                                       |
| `platform-auth`                 | 8106   | 认证服务 —— OAuth2、JWT、WebAuthn 无密码登录                                             |
| `platform-system`               | 8081   | 系统管理 —— 用户、角色、权限、部门                                                       |
| `platform-agent`                | 8217   | Agent BFF —— 面向企业/浏览器 Agent 运行时的认证与租户感知网关                            |
| `platform-file`                 | 8214   | 文件服务 —— 上传、存储抽象（S3/MinIO/本地）、病毒扫描                                    |
| `platform-product`              | 8201   | 商品中心 —— SPU/SKU、分类、品牌、属性                                                    |
| `platform-inventory`            | 8202   | 库存 —— 实时库存、预占、预警、快照                                                       |
| `scm-order`                     | 8203   | 订单 —— 生命周期状态机、支付、退款                                                       |
| `scm-warehouse`                 | 8204   | 仓储 —— 出入库、波次拣货、库位管理                                                       |
| `lms-tms`                       | 8205   | 物流 —— 承运商、运单、轨迹、路径优化                                                     |
| `scm-supplier`                  | 8206   | 供应商 —— 入驻、评估、结算                                                               |
| `scm-purchase`                  | 8207   | 采购 —— RFQ、报价、合同、采购单                                                          |
| `scm-finance`                   | 8208   | 财务 —— 结算、发票、运费规则、对账                                                       |
| `platform-message`              | 8215   | 消息通道 —— 短信 / 邮件 / 推送，分发与渠道适配                                           |
| `platform-approval`             | 8209   | 审批流 —— 可配置的审批流程                                                               |
| `platform-audit`                | 8210   | 审计 —— 操作日志、敏感操作追踪                                                           |
| `platform-notify`               | 8211   | 站内通知 —— 模板、多渠道投递                                                             |
| `platform-tenant`               | 8212   | 多租户 —— 租户生命周期、套餐、特性开关                                                   |
| `platform-document`             | 8213   | 文档生命周期 —— DOCX 渲染 + 审计追踪，代理 `platform-file` 提供字节传输                  |
| `ecom-mall`                     | 8301   | 商城 —— 电商前台、商品展示、购物车                                                       |
| `ecom-member`                   | 8302   | 会员 —— 资料、地址、积分、忠诚度                                                         |
| `ecom-promotion`                | 8303   | 营销 —— 活动、优惠券、折扣、秒杀                                                         |
| `ecom-payment`                  | 8304   | 支付 —— 支付处理、退款、对账                                                             |
| `ecom-order-center`             | 8305   | 订单中心 —— 集中式订单编排                                                               |
| `ecom-fulfillment`              | 8306   | 履约 —— 订单履约、出库、配送跟踪                                                         |
| `ecom-search`                   | 8307   | 搜索 —— Elasticsearch 全文检索                                                           |
| `ecom-analytics`                | 8308   | 数据分析 —— ClickHouse OLAP + PostgreSQL 元数据、Kafka ODS 接入                          |
| `ecom-live`                     | 8309   | 直播电商 —— 直播间、商品挂载、聊天、虚拟礼物、打赏、评价                                 |
| `platform-common`               | —      | 公共库 —— core、data、data-rw、data-rw-stub、cache、web、system-contract、monitoring、integration、decision-*、security |

### 项目结构

```
cognora-aura-platform/
├── bom/                     # 内部 BOM —— 先执行 mvn install -f bom/pom.xml
├── com.scm.parent/          # 父 POM（依赖管理）—— 构建时始终通过 -f 指定
├── （前端不在本仓库）       # 见 cognora-aura-web 仓库
├── platform/                # 平台域
│   ├── common/              # 公共库（无 Spring Boot 启动类）
│   │   ├── core/            # 工具类、异常、租户上下文
│   │   ├── data/            # MyBatis-Plus 集成、动态数据源路由
│   │   ├── data-rw/         # @Master / @Slave 读写分离
│   │   ├── data-rw-stub/    # 测试用存根实现
│   │   ├── cache/           # Caffeine + Redis、Lua 脚本中心、幂等、分布式锁
│   │   ├── web/             # Web 过滤器、REST 客户端、安全配置
│   │   ├── system-contract/ # 系统域共享契约
│   │   ├── monitoring/      # Sentinel 熔断
│   │   ├── integration/     # Kafka / RabbitMQ 消息（JacksonJsonSerializer）
│   │   ├── decision-matrix/ # 决策引擎核心类型
│   │   ├── decision-engine/ # 加权融合引擎、A/B 测试
│   │   └── security/        # 安全核心 + API
│   ├── gateway/             # API 网关（Spring Cloud Gateway，单模块）
│   ├── auth/                # 认证（OAuth2、JWT、WebAuthn，单模块）
│   ├── system/              # 系统管理（用户、角色、权限）
│   ├── agent/               # Agent BFF（面向 AI 运行时的认证网关）
│   ├── file/                # 文件服务（上传、存储抽象、OCR）
│   ├── product/             # 商品中心（api + service）
│   ├── inventory/           # 库存（api + service，Redis Lua 热路径）
│   ├── approval/            # 审批流
│   ├── audit/               # 审计日志
│   ├── notify/              # 站内通知
│   ├── tenant/              # 多租户管理
│   ├── document/            # 文档生命周期与 DOCX 模板
│   └── message/             # 短信 / 邮件 / 推送分发
├── scm/                     # 供应链域
│   ├── order/               # 订单处理（api + service，状态机）
│   ├── warehouse/           # 仓储作业
│   ├── supplier/            # 供应商管理
│   ├── purchase/            # 采购
│   └── finance/             # 财务结算
├── ecom/                    # 电商域
│   ├── mall/                # 电商前台
│   ├── member/              # 会员管理
│   ├── promotion/           # 营销（活动、优惠券、折扣）
│   ├── payment/             # 支付处理
│   ├── order-center/        # 集中式订单编排
│   ├── fulfillment/         # 订单履约与配送
│   ├── search/              # Elasticsearch 全文搜索
│   ├── analytics/           # ClickHouse OLAP + PG 元数据
│   └── live/                # 直播间、商品挂载、聊天、礼物、打赏、评价
├── lms/                     # 物流域
│   └── tms/                 # 运输管理（lms-tms）
├── deploy/                  # K8s 清单、Helm、ArgoCD、PgBouncer、Redis、Istio、混沌工程
├── scripts/                 # 数据库初始化、分区管理、压测、保留策略、质量检查
└── docs/                    # 架构、运维手册、设计规范、审计文档
```

## 关键架构模式

### 决策引擎（电商决策矩阵）

```java
// 多准则加权融合决策引擎
WeightedFusionEngine engine = new WeightedFusionEngine();
DecisionResult result = engine.evaluate(candidates, criteria, weights);

// A/B 测试支持
if (experiment.isTreatmentGroup(userId)) {
    return treatmentEngine.evaluate(candidates);
}
```

### 多租户数据路由

```java
@DS("user")  // 路由到 db_user
public class UserMapper extends BaseMapper<SysUser> { }
```

### 读写分离

```java
@Slave  // 自动路由到读副本
public List<Order> queryOrders(OrderQuery query) { }

@Master  // 强制写入主库
public void updateOrder(Order order) { }
```

### 原子库存扣减（Redis Lua）

```java
String script = """
    local stock = redis.call('GET', KEYS[1])
    if tonumber(stock) >= tonumber(ARGV[1]) then
        redis.call('DECRBY', KEYS[1], ARGV[1])
        return 1
    end
    return 0
    """;
```

### 分布式事务（Seata AT）

```java
@GlobalTransactional(name = "create-order", rollbackFor = Exception.class)
public Order createOrder(OrderDTO dto) {
    Order order = orderMapper.insert(new Order(dto));
    inventoryClient.deductStock(dto.getSkuId(), dto.getQuantity());
    paymentClient.createPayment(order.getId(), dto.getAmount());
    return order;
}
```

### 订单状态流转

```java
public enum OrderStatus {
    PENDING_PAYMENT, PAID, PENDING_SHIP, SHIPPED,
    IN_TRANSIT, DELIVERED, COMPLETED, CANCELLED, REFUNDING, REFUNDED;

    public Set<OrderStatus> validNextStatuses() {
        return switch (this) {
            case PENDING_PAYMENT -> Set.of(PAID, CANCELLED);
            case PAID           -> Set.of(PENDING_SHIP, CANCELLED, REFUNDING);
            case COMPLETED      -> Set.of();  // 终态
            // …
        };
    }
}
```

流转表是「订单下一步能做什么」的唯一事实来源，且在聚合内部而非 service 方法中校验 ——
非法流转会在写入发生之前直接抛异常。

## Kubernetes 部署

> [!NOTE]
> 9 个 `deploy/k8s/ecom-*.yaml` 清单已存在，但它们由
> `scripts/gen_ecom_k8s_manifests.py` **生成** —— 请重新生成而不是手工修改，CI 会执行
> `--check`。这些清单尚未在真实集群上验证过，只能作为起点。企业级 Agent 与浏览器
> Agent 的清单也已存在，但其运行时镜像由各自仓库维护。

```bash
# 应用全部 K8s 资源
kubectl apply -f deploy/k8s/namespace.yml
kubectl apply -f deploy/k8s/configmap.yml
kubectl apply -f deploy/k8s/secrets.yml

# 单文件清单（Deployment + Service 写在同一文件中）
kubectl apply -f deploy/k8s/platform-*.yaml
kubectl apply -f deploy/k8s/scm-*.yaml
kubectl apply -f deploy/k8s/lms-*.yaml
kubectl apply -f deploy/k8s/ecom-*.yaml

# 拆分清单（Deployment 与 Service 分文件）
kubectl apply -f deploy/k8s/*-deployment.yml
kubectl apply -f deploy/k8s/*-service.yml

# 灰度（仅 auth）
kubectl apply -f deploy/k8s/platform-auth-canary-deployment.yml
kubectl apply -f deploy/k8s/platform-auth-canary-service.yml

# 或使用 Helm（Chart 目录仍叫 scm-platform，改名尚未执行）
helm install cognora-aura-platform deploy/helm/scm-platform/

# ArgoCD GitOps
kubectl apply -f deploy/argocd/application.yaml
```

### 已具备 K8s 清单的服务

| 服务                 | 端口   | 备注                    |
| -------------------- | ------ | ----------------------- |
| `platform-gateway`   | 8761   | 已启用 HPA              |
| `platform-system`    | 8081   |                         |
| `platform-agent`     | 8217   | Agent BFF               |
| `platform-auth`      | 8106   | 另有灰度部署            |
| `platform-product`   | 8201   |                         |
| `platform-inventory` | 8202   |                         |
| `scm-order`          | 8203   |                         |
| `scm-warehouse`      | 8204   |                         |
| `lms-tms`            | 8205   |                         |
| `scm-supplier`       | 8206   |                         |
| `scm-purchase`       | 8207   |                         |
| `scm-finance`        | 8208   |                         |
| `platform-message`   | 8215   |                         |
| `platform-approval`  | 8209   |                         |
| `platform-audit`     | 8210   |                         |
| `platform-notify`    | 8211   |                         |
| `platform-tenant`    | 8212   |                         |
| `platform-document`  | 8213   |                         |
| `platform-file`      | 8214   |                         |

`ecom-*` 清单（9 个）由脚本生成；`platform-agent`、`enterprise-agent` 与
`browser-agent` 采用拆分（`-deployment.yml` / `-service.yml`）形式。

## 运维

### 基础设施

| 组件               | 用途                        | 配置                          |
| ------------------ | --------------------------- | ----------------------------- |
| **PgBouncer**      | 连接池                      | `deploy/pgbouncer/`           |
| **Redis Sentinel** | 缓存高可用                  | `deploy/redis/sentinel.conf`  |
| **PostgreSQL HA**  | 数据库高可用（Patroni）     | `deploy/postgresql/ha/`       |
| **Kafka**          | 事件流                      | Docker Compose                |
| **Debezium**       | PostgreSQL WAL CDC 同步到 Elasticsearch | `docker-compose-debezium.yml` |

### 数据库管理

```bash
# 初始化全部数据库
export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && ./scripts/db/init-all-databases.sh

# 创建未来 3 个月的分区
./scripts/db/partition/create-partitions.sh

# 删除过期分区（默认保留 24 个月）
./scripts/db/partition/drop-old-partitions.sh

# 应用数据保留策略
./scripts/db/retention/apply-retention.sh

# 运行数据质量检查
./scripts/db/quality/check-quality.sh
```

> [!NOTE]
> 生产环境不手工执行这些脚本，而是定时调度：`maintenance` profile 下的
> `db-maintenance` Compose 服务以 loop 模式运行；`deploy/k8s/db-maintenance-cronjob.yml`
> 提供每月分区创建与每周删除/保留的 CronJob。

> [!NOTE]
> **分区表不能使用普通的 UNIQUE 约束。** PostgreSQL 要求每个唯一约束都包含分区键 ——
> `ord_order(order_no, create_time)`、`inv_reservation(reservation_no, reserved_at)`、
> `sup_purchase_order(purchase_no, create_time)`。跨分区的唯一性由应用层借助 Redis 保证。
> 另注意 `inv_reservation` 位于 `db_inventory`，`sup_purchase_order` 位于 `db_supplier`，
> 并非都在 `db_order`。

### 测试

```bash
# 单元测试（-pl 路径相对于 com.scm.parent/）
mvn test -pl ../scm/order/service -f com.scm.parent/pom.xml

# 单测试方法
mvn test -Dtest=OrderServiceTest -pl ../scm/order/service -f com.scm.parent/pom.xml

# 单模块覆盖率门槛（阈值来自 scripts/ci/coverage-baseline.tsv）
mvn verify -pl ../platform/gateway -f com.scm.parent/pom.xml \
  -Djacoco.skip=false -Djacoco.line.minimum=0.718 -Djacoco.branch.minimum=0.549

# 压测（需安装 k6）
k6 run scripts/loadtest/order-flow.js
k6 run scripts/loadtest/inventory-check.js

# E2E 测试（需安装 Playwright）
cd cognora-aura-web && npx playwright test
```

> [!NOTE]
> **覆盖率按模块 ratchet 执行。** 父 POM 中设置了 `jacoco.skip=true`，因此单纯的
> `mvn verify` 不会运行 JaCoCo。`coverage-gate` CI 任务读取
> `scripts/ci/coverage-baseline.tsv`，为每个模块传入各自的行/分支下限；模块的数值
> 只能上调。长期目标为 70% 行覆盖 / 60% 分支覆盖 —— 见
> [COVERAGE_GATE.md](./docs/development/COVERAGE_GATE.md)。标记为 `integration`
> 的测试默认被 surefire 排除，需要 Docker/Testcontainers。

## FAQ

<details>
<summary><strong>为什么每条 Maven 命令都要带 <code>-f com.scm.parent/pom.xml</code>？</strong></summary>

因为本仓库根目录没有 `pom.xml`。`com.scm.parent/pom.xml` 才是父 POM，它通过
`../platform`、`../scm`、`../ecom`、`../lms` 相对路径声明各模块。在仓库根目录执行
`mvn` 而不带该参数时，Maven 会去找一个并不存在的 POM。`-pl` 参数同样相对于
`com.scm.parent/` 解析，因此要以 `../` 开头。

根目录的 `build.bat` 正是为此固定了 GraalVM JDK 21 与本地 Maven 路径 ——
在 Windows 开发机上，Maven 与 JDK 默认并不在 `PATH` 中，且这些路径是本机专用。

</details>

<details>
<summary><strong>为什么有几个服务抢同一个端口？</strong></summary>

它们不再冲突了。签入配置中曾存在四处真实冲突 —— `platform-message`/`platform-approval`
的 8209、`schema-registry`/`platform-system` 的 8081、Grafana 与 Next.js 开发服务器的
3000，以及 `alertmanager`/Kafka 的 9093 —— 每一处都只有在启动第二个进程时才会暴露。
现在均已在配置中修复：

| 原冲突 | 现在 |
|---|---|
| `platform-message` 8209 = `platform-approval` 8209 | `platform-message` → **8215** |
| `schema-registry` 宿主 8081 = `platform-system` 8081 | schema-registry → 宿主 **18081**（容器仍为 8081） |
| Grafana 宿主 3000 = 前端开发服务器 3000 | Grafana → 宿主 **13000**（容器仍为 3000） |
| `alertmanager` 宿主 9093 = Kafka 9093 | alertmanager → 宿主 **9094**（容器仍为 9093） |

`python3 scripts/ci/check_port_conflicts.py` 在 CI 中运行，引入新冲突即失败；
因此这张表是历史记录，而不是绕开办法。

</details>

<details>
<summary><strong>直接使用仓库里的凭据跑，安全吗？</strong></summary>

本地开发可以。签入的 `docker-compose.yml`、Helm `values*.yaml` 与
`deploy/k8s/secrets.yml` 中都是**占位符**凭据（`changeme` 之类）。

任何不属于本机的部署，都必须先通过环境变量或密钥管理系统设置真实值。另请注意，
数据库初始化脚本使用的默认凭据是 `admin` / `admin123`，与 `.env.example` 中的
`changeme` 占位符并不相同。

</details>

<details>
<summary><strong>为什么订单状态流转是手写的，而不是用 Spring State Machine？</strong></summary>

Spring State Machine 依赖在父 POM 中已声明但并未使用。流转规则以
`validNextStatuses()` 的形式写在 `OrderStatus` 枚举中，由聚合内部的
`OrdOrder.transitionTo()` 负责校验。

对十个枚举常量使用 switch 表达式，可被检索、无需 Spring 上下文即可单元测试，
并让规则归属于聚合。对其他实体类型，通用路径是 `platform/common/web` 中的
`StatusValidator`，它委托给 `platform-system` 的 `StatusMachineDubboService`。

</details>

<details>
<summary><strong>platform-agent 是什么？</strong></summary>

`platform-agent`（:8217）是两个 AI Agent 运行时唯一的公开 Java 入口。网关将
`/platform-agent/**` 去掉前缀后转发给它；它暴露 `/api/v1/agent/**`，从 JWT 解析
租户/用户/角色，执行端点权限目录与审计注解，并以 HMAC-SHA256-V3 调用私有的
企业级 Agent（8762）与浏览器 Agent（4320）运行时。它还独占 `db_agent` 中的
`platform_agent_task` 投影，用于统一任务/审批历史。两个运行时本身位于各自仓库。

</details>

<details>
<summary><strong>为什么我的 PR 因为测试失败而变红？</strong></summary>

因为 PR 会跑真实测试。`.github/workflows/maven-build.yml` 在 PR 上执行
`mvn clean test-compile test`，单元测试失败会让必检项 **Build and Test** 失败。
同一任务还会执行 OpenAPI 快照漂移检查、权限注解/权限目录检查、端口冲突检查、
发版版本一致性检查（`check_release_version.py`）和 ecom K8s 清单生成检查。
推送到 `master`/`develop` 的构建会执行 `mvn clean verify`，
外加一项 schema 校验：任何列出的表若缺少 `tenant_id` 列即失败（14 个数据库）。
独立的 `coverage-gate` 任务执行按模块 ratchet；前端门禁已迁到
`cognora-aura-web` 仓库。

不要依赖排队或被取消的运行来拦截回归 —— 请先在本地跑测试。

</details>

<details>
<summary><strong>启动核心服务需要 Elasticsearch、ClickHouse 或 Debezium 吗？</strong></summary>

不需要。核心供应链服务依赖 PostgreSQL、Redis 与 Nacos。Elasticsearch 支撑
`ecom-search`，ClickHouse 支撑 `ecom-analytics`，Debezium 负责捕获 PostgreSQL
WAL 变更并投递到 Elasticsearch —— 只有运行依赖它们的服务时才需要。

</details>

<details>
<summary><strong>每个服务的数据存在哪里？</strong></summary>

多数服务独占一个独立的 PostgreSQL 数据库 —— `db_order`、`db_inventory`、
`db_product` 等。只有 `platform-system` 通过 `@DS` 在多个库之间路由
（`db_user`、`db_org`、`db_permission` 等）；电商服务则有意复用数据库
（`ecom-member` → `db_user`、`ecom-payment` → `db_finance`、
`ecom-mall`/`ecom-order-center`/`ecom-live` → `db_order`、`ecom-fulfillment` → `db_warehouse`），
其中 `ecom-promotion` 使用 `db_promotion`、`ecom-analytics` 使用 `db_analytics`、
`ecom-search` 仅依赖 Elasticsearch，`platform-agent` 独占 `db_agent`。不存在跨库 JOIN；
跨库读取隔离在各服务自己的查询类中（例如 `platform-system` 的
`*CrossDatabaseQueryService`）。

所有业务表都必须带 `tenant_id` 列。这一点由 CI
（`scripts/db/ci_validate_tenant_id.sql`）在 14 个数据库上强制校验，缺失则构建失败。

</details>

<details>
<summary><strong>服务起不来该怎么排查？</strong></summary>

先确认启动顺序 —— 基础设施、网关、认证、系统，然后才是业务服务。先于 `platform-system`
启动的服务会因 Dubbo 调用无法解析而失败，先于 Nacos 就绪启动的服务则无法注册。

之后确认端口是否真的空闲 —— 残留的本地进程是最常见的原因。
`python3 scripts/ci/check_port_conflicts.py` 能校验签入配置，但看不到已经占用端口的进程。

</details>

## 文档

阅读顺序参见 [docs/README.md](./docs/README.md)。按领域查阅：

- [微服务架构](./docs/design/ARCHITECTURE.md) —— 服务拆分、数据库设计思想、技术栈选型
- [CQRS 架构](./docs/design/CQRS_ARCHITECTURE.md) —— 跨库查询优化
- [架构决策记录](./docs/design/ADR.md) —— 重大取舍背后的理由
- [多租户完整指南](./docs/multi-tenant/MULTI_TENANT_GUIDE.md) —— 隔离模型与权限设计
- [开发规范](./docs/development/DEVELOPMENT_STANDARDS.md) —— 编码、配置与 API 约定
- [数据库迁移](./docs/development/DATABASE_MIGRATIONS.md) —— Flyway 规则与 schema 变更归属
- [读写分离](./docs/guides/READ_WRITE_SEPARATION_GUIDE.md) —— 七个读写分离服务的 `@Master`/`@Slave` 路由
- [API 设计](./docs/technical/API_DESIGN.md) 与 [数据库设计](./docs/technical/DATABASE_DESIGN.md)
- [集成指南](./docs/guides/) —— Seata AT、Seata TCC、XXL-Job、Elasticsearch
- [内部签名契约](./docs/security/INTERNAL_SIGNATURE_CONTRACT.md) —— 服务间调用的 HMAC 签名
- [密钥与启动守卫](./docs/security/SECRETS_AND_STARTUP_GUARDS.md) —— 生产 profile 密钥强制校验
- [运维手册](./docs/operations/OPERATIONS_MANUAL.md) —— 部署、监控、故障处理
- [应急手册](./docs/operations/runbooks/) —— 发布回滚、数据库故障切换、Redis 故障切换、事件响应
- [告警](./docs/operations/ALERTING.md) —— Alertmanager 路由与审计拒绝告警
- [覆盖率门禁](./docs/development/COVERAGE_GATE.md) —— 按模块 ratchet 与如何上调基线
- [权限解析契约](./docs/security/PERMISSION_RESOLUTION_CONTRACT.md) —— 权限查询失败即拒绝
- [性能基准](./docs/project-management/PERFORMANCE_BENCHMARK.md) —— 压测目标与基线
- [快速开始](./QUICK_START.md) —— 中文精简搭建指南（部分内容已过时，以上文步骤为准）

安全问题请通过 [SECURITY.md](./SECURITY.md) 反馈。

## Star 历程

<a href="https://www.star-history.com/?repos=dengxingzhi000%2Fcognora-aura-platform&amp;type=date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date&amp;theme=dark&amp;legend=top-left" />
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date" />
    <img alt="Cognora Aura Platform GitHub star 历程" src="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date" />
  </picture>
</a>

## 关联项目

- **[cognora-enterprise-agent](https://github.com/dengxingzhi000/cognora-enterprise-agent)** —— 基于本平台的 Python AI 运维 Agent：自研 Agent Runtime（Planner/Executor 循环），覆盖订单故障排查、报销合规审查、销售数据分析，含 Tools/MCP、RAG、Memory、Policy/HITL、Workflow 与 Eval/可观测。

## 贡献指南

欢迎参与！[提交 Issue](https://github.com/dengxingzhi000/cognora-aura-platform/issues)
反馈缺陷或提出新功能，或发送 Pull Request 改进代码与文档。

请先阅读 [CONTRIBUTING.md](./CONTRIBUTING.md) —— 其中涵盖构建方式、分支约定，
以及 CI 会检查哪些内容。

1. Fork 本仓库
2. 创建特性分支（`git checkout -b feature/amazing-feature`）
3. 提交变更（`git commit -m 'feat: add amazing feature'`）
4. 推送到分支（`git push origin feature/amazing-feature`）
5. 发起 Pull Request

每次发版统一发布在 [Releases 页面](https://github.com/dengxingzhi000/cognora-aura-platform/releases)，
发版说明由 Pull Request 标签自动生成，仓库不再维护手写 changelog；
流程见[发版流程](./CONTRIBUTING.md#release-process)。并请遵循[行为准则](./CODE_OF_CONDUCT.md)。

## 许可证

[Apache License 2.0](./LICENSE)

---

<div align="center">

**为现代企业供应链管理而构建**

</div>
