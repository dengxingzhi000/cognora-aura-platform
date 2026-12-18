<div align="center">

**English** · [简体中文](./README.zh-CN.md)

# Cognora Aura Platform

### A cloud-native supply-chain and e-commerce backbone for high-concurrency workloads.

**Twenty-eight backend services. One laptop. Real distributed transactions,
Redis-hot inventory, an e-commerce layer, and a Next.js control tower.**

[![Build](https://img.shields.io/github/actions/workflow/status/dengxingzhi000/cognora-aura-platform/maven-build.yml?branch=master&style=flat-square&logo=github&label=build)](https://github.com/dengxingzhi000/cognora-aura-platform/actions)
[![Stars](https://img.shields.io/github/stars/dengxingzhi000/cognora-aura-platform?color=ffcb47&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/stargazers)
[![Forks](https://img.shields.io/github/forks/dengxingzhi000/cognora-aura-platform?color=8ae8ff&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/network/members)
[![Issues](https://img.shields.io/github/issues/dengxingzhi000/cognora-aura-platform?color=ff80eb&labelColor=black&style=flat-square&logo=github)](https://github.com/dengxingzhi000/cognora-aura-platform/issues)
[![Services](https://img.shields.io/badge/services-28-blue?style=flat-square)](#modules)
[![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white&style=flat-square)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F?logo=springboot&logoColor=white&style=flat-square)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue?style=flat-square)](./LICENSE)

**[Docs](#documentation) · [Architecture](#architecture) · [What it covers](#what-it-covers) · [Guides](#documentation)**

[Quick start](#quick-start) · [Highlights](#highlights) · [Tech stack](#tech-stack) · [Architecture](#architecture) · [What it covers](#what-it-covers) · [Modules](#modules) · [Patterns](#key-architecture-patterns) · [Deploy](#kubernetes-deployment) · [Operations](#operations) · [FAQ](#faq) · [Docs](#documentation)

<code>docker-compose up -d && PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 ./scripts/db/init-all-databases.sh</code>

</div>

> [!NOTE]
> Earlier revisions of this file listed real port collisions (message ↔ approval on
> 8209, schema-registry ↔ platform-system on 8081, Grafana ↔ the Next.js dev server on
> 3000, and alertmanager ↔ Kafka on 9093). **All are fixed in the config itself**, so
> nothing here needs a manual override any more — see [Modules](#modules).
> `scripts/ci/check_port_conflicts.py` fails the build if a new one is introduced.

---

## Related repositories

The platform is split across repositories so each layer can be versioned and
deployed independently:

| Repository | Scope | Boundary |
|------------|-------|----------|
| [`cognora-aura-platform`](https://github.com/dengxingzhi000/cognora-aura-platform) | Java backend (this repo) | Gateway, auth, system, business services and the agent BFF, infra scripts, K8s/Helm |
| [`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web) | Next.js 16 control tower | Owns `src/`, UI, API clients; consumes this repo's gateway routes and OpenAPI documents |
| [`cognora-enterprise-agent`](https://github.com/dengxingzhi000/cognora-enterprise-agent) | Enterprise agent runtime | Independent service; talks to the platform only over HTTP/Dubbo contracts |
| [`cognora-browser-agent`](https://github.com/dengxingzhi000/cognora-browser-agent) | Browser automation | Independent runtime; no build-time dependency on this repo |

The frontend used to live in `scm-web/` inside this repo; that directory was
removed after `cognora-aura-web` reached v0.3.0 with a green CI and a published
container image.

---

Building supply chain software means coordinating inventory, orders, suppliers,
warehouses, carriers, and money across systems that cannot share a transaction.
Getting that right under flash-sale traffic — and then proving it works — is the
expensive part.

Cognora Aura Platform is a working reference implementation. Twenty-eight deployable
backend services behind an API gateway, with the patterns that actually carry load
in production already wired in: Redis Lua for atomic stock deduction, Seata AT for
cross-service consistency, `@Master`/`@Slave` read-write separation, enum-driven
order state transitions, per-tenant datasource routing, and a CQRS split that
keeps cross-database reads out of the write path.

The same gateway, multi-tenant isolation, permission catalog and audit trail also
cover the e-commerce layer — mall, members, promotions, payments, order center,
fulfillment, search, analytics and live rooms.

Everything runs locally. `docker-compose up -d`, initialize the databases, build,
start the services, and open the companion `cognora-aura-web` frontend on port 3000
with no cloud account and no paid dependency.

## Quick start

> [!NOTE]
> **Start order matters.** Infrastructure → Gateway → Auth → System → business
> services. The gateway will not route correctly until Nacos is healthy, and
> business services will fail to resolve `platform-system` for permission checks until
> it is up.

### Prerequisites

- **JDK 21** — virtual threads are used on the hot paths
- **Maven 3.8+**
- **Node.js 22+** for the separate `cognora-aura-web` frontend repository
- **Docker & Docker Compose**

Every component has a working local default. No external accounts, cloud
credentials, or paid services are required. See
[Environment variables](#environment-variables) for the optional overrides.

### 1. Start infrastructure

```bash
docker-compose up -d

# Optional profiles — build the service jars first (step 3)
docker-compose --profile core up -d              # core service containers (18)
docker-compose --profile ecommerce up -d         # e-commerce services (9, incl. ecom-live)
docker-compose --profile agent up -d --build     # agent BFF + runtimes (separate repos)
```

> [!NOTE]
> The default profile brings up infrastructure only — 25 containers (Nacos,
> PostgreSQL, Redis, Kafka, RabbitMQ, Elasticsearch, Seata, XXL-Job, Sentinel,
> Prometheus/Grafana, SkyWalking, PgBouncer, schema-registry and ClickHouse).
> The `core` (18), `ecommerce` (9), `agent` (3) and `maintenance` (1) profiles
> opt in to the service containers; core services can alternatively run as local
> JVM processes (step 4). The `core`, `ecommerce` and `agent` profiles need a
> `.env` with `JWT_SECRET` (≥ 64 chars) and `API_SECRET_INTERNAL_SERVICE`
> (≥ 32 chars); see `.env.example`.

### 2. Initialize databases

```bash
# Windows
set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat

# Linux/Mac
export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && ./scripts/db/init-all-databases.sh

# Optional: fixed-UUID demo data for the UI screens (idempotent)
# Windows
set PGPASSWORD=admin123 && cd scripts\db\seed && seed-all.bat
# Linux/Mac
export PGPASSWORD=admin123 && cd scripts/db/seed && ./seed-all.sh
```

> [!WARNING]
> On Windows, `init-all-databases.bat` does not apply `028_add_tenant_id_columns.sql`
> to `db_order`, `db_inventory`, `db_warehouse`, `db_logistics`, `db_supplier` or
> `db_audit`. The seed script adds `tenant_id`/`deleted` only to the tables it
> touches; apply `028` by hand (or use the `.sh` under WSL/Git Bash) before starting
> services, otherwise reads fail with `column "tenant_id" does not exist`.

### 3. Build

```bash
# Install the internal BOM first (once per clone)
mvn install -DskipTests -f bom/pom.xml

# Build all modules
mvn clean install -DskipTests -f com.scm.parent/pom.xml

# Build a single module (-pl paths are relative to com.scm.parent/)
mvn clean package -pl ../scm/order/service -am -f com.scm.parent/pom.xml
```

> [!NOTE]
> **There is no root `pom.xml`.** Every Maven command needs
> `-f com.scm.parent/pom.xml`, which references its modules through `../platform`,
> `../scm`, `../ecom` and `../lms` paths. Dropping the flag is the single most
> common build error here, and skipping the `bom` install makes dependency
> resolution fail on a fresh clone.

### 4. Start services

```bash
# Gateway (must be first)
cd platform/gateway && mvn spring-boot:run

# Auth (HTTPS)
cd platform/auth && mvn spring-boot:run

# System
cd platform/system/service && mvn spring-boot:run

# Business services (any order)
cd platform/product/service && mvn spring-boot:run
cd platform/inventory/service && mvn spring-boot:run
cd scm/order/service && mvn spring-boot:run

# Agent BFF (optional; expects the enterprise/browser runtimes on 8762/4320)
cd platform/agent && mvn spring-boot:run
```

### 5. Frontend

The frontend is a separate repository,
[`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web):

```bash
git clone https://github.com/dengxingzhi000/cognora-aura-web.git
cd cognora-aura-web
npm ci
npm run dev
```

It is the `@cognora/aura-web` npm package and runs at **http://localhost:3000**
with built-in zh-CN and en-US language support. This repository keeps only the
backend contracts and gateway routes it consumes.

Routes are locale-prefixed — `/{locale}/login`, `/{locale}/dashboard`, … where
`locale` is `zh-CN` or `en-US`.

| Route              | Page                       |
| ------------------ | -------------------------- |
| `/{locale}/login`      | Login & authentication     |
| `/{locale}/dashboard`  | Analytics dashboard        |
| `/{locale}/product`    | Product catalog management |
| `/{locale}/order`      | Order lifecycle management |
| `/{locale}/inventory`  | Inventory & stock alerts   |
| `/{locale}/system/*`   | System settings (RBAC)     |

### Access endpoints

| Service            | URL                                                   |
| ------------------ | ----------------------------------------------------- |
| Frontend           | http://localhost:3000                                 |
| API Gateway        | http://localhost:8761                                 |
| Agent BFF          | http://localhost:8217                                 |
| Nacos Console      | http://localhost:8848/nacos                           |
| Sentinel Dashboard | http://localhost:8858                                 |
| XXL-Job Admin      | http://localhost:8088/                                |
| Prometheus         | http://localhost:9090                                 |
| Grafana            | http://localhost:13000                                |

### Environment variables

Everything defaults to a local-development value, so you can start without
setting anything. Override via your shell or a `.env` file — never commit one:

| Variable                            | Default              | Description                                                                 |
| ----------------------------------- | -------------------- | --------------------------------------------------------------------------- |
| `JWT_SECRET`                        | dev placeholder      | JWT signing key — **must be ≥ 512 bits (64 bytes)**; required in production |
| `NACOS_SERVER`                      | `localhost:8848`     | Nacos config/registry address                                               |
| `NACOS_USERNAME` / `NACOS_PASSWORD` | `nacos` / `nacos`    | Nacos auth credentials                                                      |
| `DB_HOST` / `DB_PORT`               | `localhost` / `5432` | PostgreSQL host / port                                                      |
| `DB_USERNAME` / `DB_PASSWORD`       | `admin` / `changeme` | PostgreSQL credentials                                                      |
| `REDIS_HOST` / `REDIS_PORT`         | `localhost` / `6379` | Redis host / port                                                           |
| `REDIS_PASSWORD`                    | `changeme`           | Redis password                                                              |
| `SEATA_SERVER_ADDR`                 | `127.0.0.1:8091`     | Seata server address                                                        |
| `API_SECRET_INTERNAL_SERVICE`       | dev placeholder      | Shared HMAC secret (≥ 32 chars) for audit writes and internal service calls |
| `API_SECRET_WEB_APP`                | empty                | Per-application signature secret for the web app                            |

> [!WARNING]
> **The checked-in credentials are placeholders.** `docker-compose.yml`, the Helm
> `values*.yaml` files, and `deploy/k8s/secrets.yml` all ship `changeme`-style
> defaults. Set real values through the environment or a secrets manager before
> any deployment that isn't a laptop. Note that the database init scripts use a
> different default (`admin` / `admin123`) than `.env.example` — trust the scripts.

## Highlights

| Icon | Feature                 | Description                                                                                   |
| ---- | ----------------------- | --------------------------------------------------------------------------------------------- |
| 🏗️   | **Microservices**       | 28 deployable services with API Gateway, service discovery, and config management             |
| 🔐   | **Enterprise Security** | OAuth2 + JWT + WebAuthn passwordless auth, RBAC with fine-grained data scope control          |
| 💰   | **Distributed Txn**     | Seata AT/TCC/Saga modes for cross-service data consistency                                    |
| ⚡   | **High Performance**    | Redis Lua atomic stock deduction, read-write separation, partitioned tables                   |
| 🔍   | **Full-Text Search**    | Elasticsearch-powered product search kept current by Debezium CDC (PostgreSQL WAL)           |
| 🧠   | **Decision Engine**     | E-commerce decision matrix with intelligent pricing, inventory prediction, and A/B testing    |
| 🎥   | **Live Commerce**       | Live rooms, product links, chat, virtual gifts, tipping via payment callbacks, and reviews    |
| 🤖   | **Agent Gateway**       | Authenticated, tenant-aware BFF for the enterprise and browser AI runtimes                    |
| 📊   | **Observability**       | Sentinel circuit breaking, SkyWalking tracing, Prometheus metrics, Grafana dashboards         |
| 🏢   | **Multi-Tenant**        | Tenant isolation with dynamic data source routing and configurable feature flags              |
| 🖥️   | **Modern Frontend**     | Next.js 16 App Router, shadcn/ui + Ant Design 6 (migration in progress), Zustand, TanStack Query (separate repo) |
| 📦   | **Domain-Driven**       | Clean CQRS separation, aggregate roots, domain events via Kafka/RabbitMQ                      |
| ☸️   | **Cloud Native**        | Kubernetes manifests for the core and e-commerce layers, Helm charts, ArgoCD GitOps, canary auth |

## Tech stack

| Layer          | Components                                                                                       |
| -------------- | ------------------------------------------------------------------------------------------------ |
| **Backend**    | Java 21 (Virtual Threads), Spring Boot 4.2.1, Spring Cloud 2026.0.1, Jackson 3                 |
| **Alibaba**    | Spring Cloud Alibaba 2025.1.0.0 (Nacos, Sentinel, Seata)                                         |
| **Database**   | PostgreSQL 18, MyBatis-Plus 3.5.19, Flyway 13.15.0                                               |
| **Cache**      | Redis 8 (distributed cache, Lua scripts for atomic operations)                                   |
| **Search**     | Elasticsearch 9.5.5, Debezium (PostgreSQL WAL CDC)                                               |
| **Messaging**  | Kafka (event streaming), RabbitMQ 4.4 (reliable queue)                                           |
| **RPC**        | Apache Dubbo 3.3.7 (internal service calls)                                                      |
| **Scheduling** | XXL-Job 3.5.0 (distributed task scheduling)                                                      |
| **Monitoring** | Sentinel, SkyWalking 10.4.0 (OAP), Micrometer + Prometheus                                       |
| **Frontend**   | Next.js 16 (App Router), React 19, shadcn/ui, Ant Design 6, Zustand 5, TanStack Query 5, ECharts, next-intl |
| **DevOps**     | Docker, Kubernetes, Helm, ArgoCD, GitHub Actions, SonarCloud, OWASP                              |
| **Testing**    | JUnit 5, Mockito, Testcontainers 2, k6 load testing, Playwright E2E                               |

## Architecture

```
   ┌────────────────────┐
   │  Frontend          │
   │  cognora-aura-web  │
   └────────┬───────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  API Gateway                                                 │
   │  platform-gateway                                            │
   │  :8761                                                       │
   └────────┬─────────────────────────────────────────────────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  Supply-chain core — Dubbo RPC over Nacos registry           │
   │  auth :8106 · system :8081 · file :8214 · product :8201      │
   │  inventory :8202 · order :8203 · warehouse :8204             │
   │  logistics :8205 · supplier :8206 · purchase :8207           │
   │  finance :8208 · message :8215 · approval :8209              │
   │  audit :8210 · notify :8211 · tenant :8212 · document :8213  │
   └────────┬─────────────────────────────────────────────────────┘
            │
   ┌────────▼─────────────────────────────────────────────────────┐
   │  E-commerce layer                                            │
   │  mall :8301 · member :8302 · promotion :8303                 │
   │  payment :8304 · order-center :8305 · fulfillment :8306      │
   │  search :8307 · analytics :8308 · live :8309                 │
   └──────────────────────────────────────────────────────────────┘
```

`platform-agent` (:8217) sits beside the core as the authenticated,
tenant-aware BFF for the enterprise-agent and browser-agent runtimes. The gateway
routes `/platform-agent/**` to it with the prefix stripped, and it exposes
`/api/v1/agent/**`; it is not a Dubbo provider.

Most services own their PostgreSQL database (`db_order`, `db_inventory`,
`db_product`, …); the e-commerce layer reuses existing databases instead
(`ecom-member` → `db_user`, `ecom-payment` → `db_finance`, `ecom-mall`,
`ecom-order-center` and `ecom-live` → `db_order`, `ecom-fulfillment` →
`db_warehouse`), while `ecom-promotion` uses `db_promotion`, `ecom-analytics`
uses `db_analytics`, and `ecom-search` runs on Elasticsearch only. There are no
cross-database joins anywhere in the codebase — cross-database reads are
isolated in per-service query classes (for example `platform-system`'s
`*CrossDatabaseQueryService` beans), and any write spanning two databases is
wrapped in `@GlobalTransactional` so Seata can roll it back.

## What it covers

Every scenario below is implemented by the listed services. The right-hand column
names the constraint that actually shapes the design, not just the config.

| Scenario                  | What the platform does                                                                        | Services and constraints                                                                            |
| ------------------------- | --------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| Flash-sale ordering       | Campaign pricing, stock reservation with 900s auto-release, atomic deduction under contention | `promotion` 8303, `inventory` 8202, `order` 8203 — Redis Lua only, never PostgreSQL on the hot path |
| Order lifecycle           | Enum-driven state machine, event-sourced status history, idempotent creation by request ID    | `order` 8203 — transitions enforced in `OrderStatus.canTransitionTo()`                              |
| Distributed consistency   | One transaction spanning order → inventory → payment, with compensation on failure            | `@GlobalTransactional`; every database needs an `undo_log` table                                    |
| Multi-tenant SaaS         | Dynamic datasource routing per bounded context, per-tenant feature flags, tenant-scoped rows  | `@DS("user" \| "org" \| …)`, `TenantContextHolder`; `tenant_id` on every table, CI-enforced         |
| Procurement to receiving  | RFQ → quotation → contract → purchase order → goods receipt                                   | `purchase` 8207, `supplier` 8206, `warehouse` 8204                                                  |
| Warehouse execution       | Inbound and outbound, wave picking, bin location management                                   | `warehouse` 8204                                                                                    |
| Shipping and tracking     | Waybill creation, carrier integration, route optimization, delivery tracking                  | `logistics` 8205, `fulfillment` 8306                                                                |
| Payments and settlement   | Payment intents, refunds, reconciliation, invoicing                                           | `payment` 8304, `finance` 8208                                                                      |
| Approval and audit trails | Configurable approval chains, operation logs, sensitive-action tracking                       | `approval` 8209, `audit` 8210                                                                       |
| Product search            | Elasticsearch full-text search kept current by PostgreSQL WAL capture, not by application writes | `search` 8307, Debezium → Elasticsearch                                                              |
| Analytics                 | ClickHouse OLAP with PostgreSQL metadata and Kafka ODS ingestion                              | `analytics` 8308 — ClickHouse 8123                                                                  |
| Live commerce             | Live rooms with product links, chat, virtual gifts, tips via payment callbacks, review moderation | `ecom-live` 8309 — shares `db_order`, own `flyway_history_live` migration history                |
| Identity and access       | OAuth2 + JWT + WebAuthn passwordless, RBAC with row-level data scope                          | `auth` 8106, `system` 8081                                                                          |
| Document lifecycle        | DOCX template rendering with an audit trail, byte storage proxied to the file service         | `document` 8213 → `file` 8214                                                                       |
| AI agent operations       | Tenant/user/role resolution, permission checks and audit annotations, unified task history     | `platform-agent` 8217 — HMAC-SHA256-V3 calls to the private enterprise (8762) and browser (4320) runtimes |

> [!NOTE]
> The decision engine (`platform/common/decision-engine`, `platform/common/decision-matrix`)
> is a **library**, not a separately deployed service. It's consumed by
> `promotion`, `order`, and `analytics` rather than running on its own port.

## Modules

> [!NOTE]
> Ports in the **8201–8215** range form the supply-chain core (the Compose
> `core` profile overrides `platform-message` to **8216**), with `platform-agent`
> on **8217**; **8301–8309** is the e-commerce layer. `platform-tenant` listens
> on **8212**; its per-database routing flag is orthogonal to the HTTP port.
> Business services follow an **api / service split** — `api/` holds the Dubbo
> RPC interfaces and DTOs, `service/` is the deployable Spring Boot app.
> `platform-gateway`, `platform-auth`, `platform-agent` and `ecom-live` are flat
> single modules; `platform-system` exposes only a `service/` child (no `api/`),
> `lms/tms` uses the usual `api/` + `service/` layout, and everything under
> `platform/common` is a shared library.

| Module                          | Port   | Description                                                                                       |
| ------------------------------- | ------ | ------------------------------------------------------------------------------------------------- |
| `cognora-aura-web`              | 3000   | Frontend (separate repo) — Next.js 16, shadcn/ui + Ant Design 6, Zustand, TanStack Query           |
| `platform-gateway`              | 8761   | API Gateway — routing, rate limiting, cross-cutting concerns                                      |
| `platform-auth`                 | 8106   | Authentication — OAuth2, JWT, WebAuthn passwordless login                                         |
| `platform-system`               | 8081   | System management — users, roles, permissions, departments                                        |
| `platform-agent`                | 8217   | Agent BFF — authenticated, tenant-aware gateway for the enterprise and browser agent runtimes      |
| `platform-file`                 | 8214   | File service — upload, storage abstraction (S3/MinIO/local), virus scan                           |
| `platform-product`              | 8201   | Product catalog — SPU/SKU, categories, brands, attributes                                         |
| `platform-inventory`            | 8202   | Inventory — real-time stock, reservations, alerts, snapshots                                      |
| `scm-order`                     | 8203   | Orders — lifecycle state machine, payments, refunds                                               |
| `scm-warehouse`                 | 8204   | Warehouse — inbound/outbound, wave picking, location management                                   |
| `lms-tms`                       | 8205   | Transport management — carriers, waybills, tracking, route optimization                           |
| `scm-supplier`                  | 8206   | Suppliers — onboarding, evaluation, settlements                                                   |
| `scm-purchase`                  | 8207   | Procurement — RFQ, quotations, contracts, purchase orders                                         |
| `scm-finance`                   | 8208   | Finance — settlements, invoices, freight rules, reconciliation                                    |
| `platform-message`              | 8215   | Messaging — SMS / email / push dispatch, channel adapters                                         |
| `platform-approval`             | 8209   | Approval workflows — configurable approval processes                                              |
| `platform-audit`                | 8210   | Audit — operation logs, sensitive operation tracking                                              |
| `platform-notify`               | 8211   | In-app notifications — templates, multi-channel delivery                                          |
| `platform-tenant`               | 8212   | Multi-tenant — tenant lifecycle, packages, feature flags                                          |
| `platform-document`             | 8213   | Document lifecycle — DOCX rendering + audit trail, proxies `platform-file` for byte transfer      |
| `ecom-mall`                     | 8301   | Mall — e-commerce storefront, product display, cart                                               |
| `ecom-member`                   | 8302   | Member management — profiles, addresses, points, loyalty programs                                 |
| `ecom-promotion`                | 8303   | Promotions — campaigns, coupons, discounts, flash sales                                           |
| `ecom-payment`                  | 8304   | Payment — payment processing, refunds, reconciliation                                             |
| `ecom-order-center`             | 8305   | Order center — centralized order orchestration                                                    |
| `ecom-fulfillment`              | 8306   | Fulfillment — order fulfillment, shipping, delivery tracking                                      |
| `ecom-search`                   | 8307   | Search — Elasticsearch-powered full-text product search                                           |
| `ecom-analytics`                | 8308   | Analytics — ClickHouse OLAP + PostgreSQL metadata, Kafka ODS ingestion                            |
| `ecom-live`                     | 8309   | Live commerce — live rooms, product links, chat, virtual gifts, tipping, reviews                   |
| `platform-common`               | —      | Shared libraries — core, data, data-rw, data-rw-stub, cache, web, system-contract, monitoring, integration, decision-*, security |

### Project structure

```
cognora-aura-platform/
├── bom/                     # Internal BOM — install first (mvn install -f bom/pom.xml)
├── com.scm.parent/          # Parent POM (dependency management) — always build via -f
├── platform/                # Platform domain
│   ├── common/              # Shared libraries (no Spring Boot main)
│   │   ├── core/            # Utilities, exceptions, TenantContextHolder
│   │   ├── data/            # MyBatis-Plus integration, dynamic-datasource routing
│   │   ├── data-rw/         # @Master / @Slave read-write separation
│   │   ├── data-rw-stub/    # Stub variant for tests
│   │   ├── cache/           # Caffeine + Redis, Lua script center, idempotency, locks
│   │   ├── web/             # Web filters, REST clients, security config
│   │   ├── system-contract/ # Shared system-domain contracts
│   │   ├── monitoring/      # Sentinel circuit breaker
│   │   ├── integration/     # Kafka / RabbitMQ messaging (JacksonJsonSerializer)
│   │   ├── decision-matrix/ # Decision engine core types
│   │   ├── decision-engine/ # Weighted-fusion engine, A/B testing
│   │   └── security/        # Security core + api
│   ├── gateway/             # API Gateway (Spring Cloud Gateway, flat module)
│   ├── auth/                # Authentication (OAuth2, JWT, WebAuthn — flat module)
│   ├── system/              # System management (users, roles, permissions)
│   ├── agent/               # Agent BFF (authenticated gateway for the AI runtimes)
│   ├── file/                # File service (upload, storage abstraction, OCR)
│   ├── product/             # Product catalog (api + service)
│   ├── inventory/           # Inventory (api + service, Redis Lua hot path)
│   ├── approval/            # Approval workflows
│   ├── audit/               # Audit logging
│   ├── notify/              # In-app notifications
│   ├── tenant/              # Multi-tenant management
│   ├── document/            # Document lifecycle & DOCX templates
│   └── message/             # SMS / email / push dispatch
├── scm/                     # Supply-chain domain
│   ├── order/               # Order processing (api + service, state machine)
│   ├── warehouse/           # Warehouse operations
│   ├── supplier/            # Supplier management
│   ├── purchase/            # Procurement
│   └── finance/             # Financial settlement
├── ecom/                    # E-commerce domain
│   ├── mall/                # E-commerce storefront
│   ├── member/              # Member management
│   ├── promotion/           # Promotions (campaigns, coupons, discounts)
│   ├── payment/             # Payment processing
│   ├── order-center/        # Centralized order orchestration
│   ├── fulfillment/         # Order fulfillment & shipping
│   ├── search/              # Elasticsearch full-text search
│   ├── analytics/           # ClickHouse OLAP + PG metadata
│   └── live/                # Live rooms, product links, chat, gifts, tipping, reviews
├── lms/                     # Logistics domain
│   └── tms/                 # Transport management (lms-tms)
├── deploy/                  # K8s manifests, Helm, ArgoCD, PgBouncer, Redis, Istio, chaos
├── scripts/                 # DB init, partition mgmt, load tests, retention, quality
└── docs/                    # Architecture, runbooks, design specs, audits
```

## Key architecture patterns

### Decision engine (e-commerce decision matrix)

```java
// Weighted fusion engine for multi-criteria decision making
WeightedFusionEngine engine = new WeightedFusionEngine();
DecisionResult result = engine.evaluate(candidates, criteria, weights);

// A/B testing support
if (experiment.isTreatmentGroup(userId)) {
    return treatmentEngine.evaluate(candidates);
}
```

### Multi-tenant data routing

```java
@DS("user")  // Routes to db_user
public class UserMapper extends BaseMapper<SysUser> { }
```

### Read-write separation

```java
@Slave  // Auto-route to read replica
public List<Order> queryOrders(OrderQuery query) { }

@Master  // Force write to primary
public void updateOrder(Order order) { }
```

### Atomic stock deduction (Redis Lua)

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

### Distributed transaction (Seata AT)

```java
@GlobalTransactional(name = "create-order", rollbackFor = Exception.class)
public Order createOrder(OrderDTO dto) {
    Order order = orderMapper.insert(new Order(dto));
    inventoryClient.deductStock(dto.getSkuId(), dto.getQuantity());
    paymentClient.createPayment(order.getId(), dto.getAmount());
    return order;
}
```

### Order state transitions

```java
public enum OrderStatus {
    PENDING_PAYMENT, PAID, PENDING_SHIP, SHIPPED,
    IN_TRANSIT, DELIVERED, COMPLETED, CANCELLED, REFUNDING, REFUNDED;

    public Set<OrderStatus> validNextStatuses() {
        return switch (this) {
            case PENDING_PAYMENT -> Set.of(PAID, CANCELLED);
            case PAID           -> Set.of(PENDING_SHIP, CANCELLED, REFUNDING);
            case COMPLETED      -> Set.of();  // terminal
            // …
        };
    }
}
```

The transition table is the single source of truth for what an order can do next,
and it is enforced in the aggregate rather than in a service method — an illegal
transition throws before a write is attempted.

## Kubernetes deployment

> [!NOTE]
> The 9 `deploy/k8s/ecom-*.yaml` manifests now exist, but they are **generated**
> by `scripts/gen_ecom_k8s_manifests.py` — regenerate instead of editing, and CI
> runs `--check`. They have not been exercised against a real cluster; treat them
> as a starting point. The enterprise-agent and browser-agent manifests are also
> present, but their runtime images are owned by their own repositories.

```bash
# Apply all K8s resources
kubectl apply -f deploy/k8s/namespace.yml
kubectl apply -f deploy/k8s/configmap.yml
kubectl apply -f deploy/k8s/secrets.yml

# Single-file manifests (Deployment + Service in one file)
kubectl apply -f deploy/k8s/platform-*.yaml
kubectl apply -f deploy/k8s/scm-*.yaml
kubectl apply -f deploy/k8s/lms-*.yaml
kubectl apply -f deploy/k8s/ecom-*.yaml

# Split manifests (Deployment and Service in separate files)
kubectl apply -f deploy/k8s/*-deployment.yml
kubectl apply -f deploy/k8s/*-service.yml

# Canary (auth only)
kubectl apply -f deploy/k8s/platform-auth-canary-deployment.yml
kubectl apply -f deploy/k8s/platform-auth-canary-service.yml

# Or use Helm (chart directory is still named scm-platform — rename is pending)
helm install cognora-aura-platform deploy/helm/scm-platform/

# ArgoCD GitOps
kubectl apply -f deploy/argocd/application.yaml
```

### Services with K8s manifests

| Service              | Port   | Notes                 |
| -------------------- | ------ | --------------------- |
| `platform-gateway`   | 8761   | HPA-enabled           |
| `platform-system`    | 8081   |                       |
| `platform-agent`     | 8217   | Agent BFF             |
| `platform-auth`      | 8106   | Plus canary deployment |
| `platform-product`   | 8201   |                       |
| `platform-inventory` | 8202   |                       |
| `scm-order`          | 8203   |                       |
| `scm-warehouse`      | 8204   |                       |
| `lms-tms`            | 8205   |                       |
| `scm-supplier`       | 8206   |                       |
| `scm-purchase`       | 8207   |                       |
| `scm-finance`        | 8208   |                       |
| `platform-message`   | 8215   |                       |
| `platform-approval`  | 8209   |                       |
| `platform-audit`     | 8210   |                       |
| `platform-notify`    | 8211   |                       |
| `platform-tenant`    | 8212   |                       |
| `platform-document`  | 8213   |                       |
| `platform-file`      | 8214   |                       |

`ecom-*` manifests (9) are generated; `platform-agent`, `enterprise-agent` and
`browser-agent` ship split `-deployment.yml` / `-service.yml` pairs.

## Operations

### Infrastructure

| Component          | Purpose                      | Config                        |
| ------------------ | ---------------------------- | ----------------------------- |
| **PgBouncer**      | Connection pooling           | `deploy/pgbouncer/`           |
| **Redis Sentinel** | Cache HA                     | `deploy/redis/sentinel.conf`  |
| **PostgreSQL HA**  | Database HA with Patroni     | `deploy/postgresql/ha/`       |
| **Kafka**          | Event streaming              | Docker Compose                |
| **Debezium**       | PostgreSQL WAL CDC into Elasticsearch | `docker-compose-debezium.yml` |

### Database management

```bash
# Initialize all databases
export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && ./scripts/db/init-all-databases.sh

# Create partitions (next 3 months)
./scripts/db/partition/create-partitions.sh

# Drop old partitions (24-month retention)
./scripts/db/partition/drop-old-partitions.sh

# Apply data retention policies
./scripts/db/retention/apply-retention.sh

# Run data quality checks
./scripts/db/quality/check-quality.sh
```

> [!NOTE]
> In production these scripts are scheduled, not run by hand: the
> `db-maintenance` compose service under the `maintenance` profile runs them in
> loop mode, and `deploy/k8s/db-maintenance-cronjob.yml` ships the monthly
> partition-creation and weekly drop/retention CronJobs.

> [!NOTE]
> **Partitioned tables can't use a plain UNIQUE constraint.** PostgreSQL
> requires the partition key in every unique constraint — `ord_order(order_no,
create_time)`, `inv_reservation(reservation_no, reserved_at)`,
> `sup_purchase_order(purchase_no, create_time)`. Uniqueness that spans partitions
> is enforced at the application layer via Redis. Note that `inv_reservation`
> lives in `db_inventory` and `sup_purchase_order` in `db_supplier`, not `db_order`.

### Testing

```bash
# Unit tests (-pl paths are relative to com.scm.parent/)
mvn test -pl ../scm/order/service -f com.scm.parent/pom.xml

# Single test
mvn test -Dtest=OrderServiceTest -pl ../scm/order/service -f com.scm.parent/pom.xml

# Coverage gate for one module (thresholds come from scripts/ci/coverage-baseline.tsv)
mvn verify -pl ../platform/gateway -f com.scm.parent/pom.xml \
  -Djacoco.skip=false -Djacoco.line.minimum=0.718 -Djacoco.branch.minimum=0.549

# Load tests (requires k6)
k6 run scripts/loadtest/order-flow.js
k6 run scripts/loadtest/inventory-check.js

# E2E tests (in the separate frontend repo, requires Playwright)
cd cognora-aura-web && npm run test:e2e
```

> [!NOTE]
> **Coverage is gated by a per-module ratchet.** `jacoco.skip=true` is set in the
> parent POM, so a plain `mvn verify` never runs JaCoCo. The `coverage-gate` CI job
> reads `scripts/ci/coverage-baseline.tsv` and passes each module its own line and
> branch minimum; a module's numbers may only go up. The long-term target is 70%
> line / 60% branch — see [COVERAGE_GATE.md](./docs/development/COVERAGE_GATE.md).
> Tests tagged `integration` are excluded by surefire by default and need
> Docker/Testcontainers.

## FAQ

<details>
<summary><strong>Why does every Maven command need <code>-f com.scm.parent/pom.xml</code>?</strong></summary>

There is no root `pom.xml` in this repository. `com.scm.parent/pom.xml` is the
parent POM and it declares its modules with `../platform`, `../scm`, `../ecom`
and `../lms` relative paths. If you run `mvn` from the repository root without
the flag, Maven looks for a POM that isn't there. `-pl` arguments are resolved
relative to `com.scm.parent/` too, so they start with `../`.

The root `build.bat` pins a GraalVM JDK 21 and a local Maven path for
this reason — Maven and the JDK are not on `PATH` by default on Windows dev
machines, and those paths are machine-specific.

</details>

<details>
<summary><strong>Why do several services want the same port?</strong></summary>

They no longer do. Four collisions used to exist in the checked-in config —
`platform-message`/`platform-approval` on 8209, `schema-registry`/`platform-system`
on 8081, Grafana/the Next.js dev server on 3000, and `alertmanager`/Kafka on 9093 —
and each was only discoverable by starting the second process. They are now
resolved in the config:

| Was | Now |
|---|---|
| `platform-message` 8209 = `platform-approval` 8209 | `platform-message` module default → **8215** (Compose overrides to **8216**) |
| `schema-registry` host 8081 = `platform-system` 8081 | schema-registry → host **18081** (container still 8081) |
| Grafana host 3000 = frontend dev server 3000 | Grafana → host **13000** (container still 3000) |
| `alertmanager` host 9093 = Kafka 9093 | Kafka external listener → host **9094** (container still 9093); alertmanager stays on **9093** |

`python3 scripts/ci/check_port_conflicts.py` runs in CI and fails the build when a
new collision is introduced, so this table is history rather than a workaround.

</details>

<details>
<summary><strong>Is it safe to run with the credentials in the repo?</strong></summary>

For local development, yes. The checked-in `docker-compose.yml`, Helm
`values*.yaml`, and `deploy/k8s/secrets.yml` all contain **placeholder**
credentials (`changeme` and similar).

Set real values through environment variables or a secrets manager before any
deployment that isn't your laptop. Note that the database init scripts use
`admin` / `admin123` as their default, which differs from the `changeme`
placeholders in `.env.example`.

</details>

<details>
<summary><strong>Why are order status transitions hand-rolled instead of using Spring State Machine?</strong></summary>

The Spring State Machine dependency is declared in the parent POM but is not
used. The transitions live in the `OrderStatus` enum as a `validNextStatuses()`
switch, and `OrdOrder.transitionTo()` validates against it inside the aggregate.

A switch expression over ten enum constants is greppable, unit-testable without a
Spring context, and gives the aggregate ownership of the rule. For other entity
types the generic path is `StatusValidator` in `platform/common/web`, which delegates
to `StatusMachineDubboService` in `platform-system`.

</details>

<details>
<summary><strong>What is <code>platform-agent</code>?</strong></summary>

`platform-agent` (:8217) is the single public Java entry point for the two AI agent
runtimes. The gateway routes `/platform-agent/**` to it with the prefix stripped;
it exposes `/api/v1/agent/**`, resolves tenant/user/role from the JWT, applies the
endpoint permission catalog and audit annotations, and calls the private
enterprise-agent (8762) and browser-agent (4320) runtimes with HMAC-SHA256-V3
signatures. It also owns the `platform_agent_task` projection in `db_agent` for
unified task/approval history. The runtimes themselves live in their own
repositories.

</details>

<details>
<summary><strong>Why did my pull request go red on tests?</strong></summary>

Because pull requests run the real test suite. `.github/workflows/maven-build.yml`
runs `mvn clean test-compile test` on PRs, so a failing unit test fails the
required **Build and Test** check. The same job also runs the OpenAPI snapshot
drift check, the permission-annotation/catalog checks, the port-conflict check,
the release-version check and the generated ecom K8s manifest check. Push builds
to `master`/`develop` run `mvn clean verify` plus the schema validation that fails
if any listed table is missing a `tenant_id` column (14 databases). The separate
`coverage-gate` job enforces the per-module ratchet, and the frontend gates now
live in the `cognora-aura-web` repository.

Don't rely on a queued or cancelled run to catch a regression — run the suite
locally first.

</details>

<details>
<summary><strong>Do I need Elasticsearch, ClickHouse, or Debezium running to start the core services?</strong></summary>

No. The core supply-chain services need PostgreSQL, Redis, and Nacos. Elasticsearch
backs `ecom-search`, ClickHouse backs `ecom-analytics`, and Debezium captures
PostgreSQL WAL changes into Elasticsearch — those three are only required if you're running the modules
that depend on them.

</details>

<details>
<summary><strong>Where does each service store its data?</strong></summary>

Most services own a separate PostgreSQL database — `db_order`, `db_inventory`,
`db_product`, and so on. `platform-system` is the only service that routes between
several of them with `@DS` (`db_user`, `db_org`, `db_permission`, …); the
e-commerce services deliberately share existing databases (`ecom-member` →
`db_user`, `ecom-payment` → `db_finance`, `ecom-mall`/`ecom-order-center`/`ecom-live`
→ `db_order`, `ecom-fulfillment` → `db_warehouse`), while `ecom-promotion` uses
`db_promotion`, `ecom-analytics` uses `db_analytics`, `ecom-search` is
Elasticsearch-only, and `platform-agent` owns `db_agent`. There are no
cross-database joins; cross-database reads are isolated in per-service query
classes (for example `platform-system`'s `*CrossDatabaseQueryService` beans).

Every business table must carry a `tenant_id` column. This is enforced by CI
(`scripts/db/ci_validate_tenant_id.sql`) across 14 databases, and the build
fails without it.

</details>

<details>
<summary><strong>What should I do if a service won't start?</strong></summary>

Check the start order first — infrastructure, then Gateway, Auth, System, then
business services. A service started before `platform-system` will fail to resolve
permission lookups over Dubbo, and one started before Nacos is healthy will fail
to register.

After that, check that the port is actually free — a stale local process is the
most common cause. `python3 scripts/ci/check_port_conflicts.py` validates the
checked-in configuration, but it cannot see a process already holding the port.

</details>

## Documentation

Start with [docs/README.md](./docs/README.md) for the reading order. For specific
areas:

- [Architecture](./docs/design/ARCHITECTURE.md) — service decomposition, database philosophy, stack decisions
- [CQRS architecture](./docs/design/CQRS_ARCHITECTURE.md) — cross-database query optimization
- [Architecture decision records](./docs/design/ADR.md) — the reasoning behind the major calls
- [Multi-tenant guide](./docs/multi-tenant/MULTI_TENANT_GUIDE.md) — isolation model, permission design
- [Development standards](./docs/development/DEVELOPMENT_STANDARDS.md) — coding, config, and API conventions
- [Database migrations](./docs/development/DATABASE_MIGRATIONS.md) — Flyway rules and where schema changes belong
- [Read-write separation](./docs/guides/READ_WRITE_SEPARATION_GUIDE.md) — `@Master`/`@Slave` routing for the seven read-write services
- [API design](./docs/technical/API_DESIGN.md) and [database design](./docs/technical/DATABASE_DESIGN.md)
- [Integration guides](./docs/guides/) — Seata AT, Seata TCC, XXL-Job, Elasticsearch
- [Internal signature contract](./docs/security/INTERNAL_SIGNATURE_CONTRACT.md) — HMAC signing for service-to-service calls
- [Secrets and startup guards](./docs/security/SECRETS_AND_STARTUP_GUARDS.md) — production-profile secret enforcement
- [Operations manual](./docs/operations/OPERATIONS_MANUAL.md) — deployment, monitoring, incident handling
- [Runbooks](./docs/operations/runbooks/) — deployment rollback, database failover, Redis failover, incident response
- [Alerting](./docs/operations/ALERTING.md) — Alertmanager routing and audit-rejection alerts
- [Coverage gate](./docs/development/COVERAGE_GATE.md) — per-module ratchet and how to raise a baseline
- [Permission resolution contract](./docs/security/PERMISSION_RESOLUTION_CONTRACT.md) — fail-closed permission lookup
- [Performance benchmarks](./docs/project-management/PERFORMANCE_BENCHMARK.md) — load targets and baselines
- [Quick start](./QUICK_START.md) — short Chinese setup guide (partly stale; the steps above are authoritative)

Report vulnerabilities through [SECURITY.md](./SECURITY.md).

## Star history

<a href="https://www.star-history.com/?repos=dengxingzhi000%2Fcognora-aura-platform&amp;type=date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date&amp;theme=dark&amp;legend=top-left" />
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date" />
    <img alt="Cognora Aura Platform GitHub star history" src="https://api.star-history.com/chart?repos=dengxingzhi000/cognora-aura-platform&amp;type=date" />
  </picture>
</a>

## Related projects

- **[cognora-enterprise-agent](https://github.com/dengxingzhi000/cognora-enterprise-agent)** — Python AI operations agent built on this platform: a self-built agent runtime (Planner/Executor loop) for order-incident triage, reimbursement compliance review, and sales analysis, with tools/MCP, RAG, memory, policy/HITL, workflows, and eval/observability.

## Contributing

We'd love your help! [Open an issue](https://github.com/dengxingzhi000/cognora-aura-platform/issues)
to report a bug or suggest a feature, or send a pull request to improve the code
or docs.

Please read [CONTRIBUTING.md](./CONTRIBUTING.md) first — it covers the build, the
branch conventions, and what CI will check.

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'feat: add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a pull request

Every release is published on the [Releases page](https://github.com/dengxingzhi000/cognora-aura-platform/releases)
with notes generated from pull-request labels — there is no hand-written changelog;
see the [release process](./CONTRIBUTING.md#release-process). Everyone is expected
to follow the [code of conduct](./CODE_OF_CONDUCT.md).

## License

[Apache License 2.0](./LICENSE)

---

<div align="center">

**Built with ❤️ for enterprise supply chain management**

</div>
