# 部署指南（docker-compose / K8s / Helm / ArgoCD）

> 现状：生产栈跑在远程 VM 的 **docker-compose**（基础设施 + 电商层容器），核心服务
> （网关/认证/系统/业务）以 JVM 进程运行。仓库内同时维护完整的 **K8s 资产**
> （`deploy/k8s/`、`deploy/helm/`、`deploy/argocd/`）供集群化部署。
> 相关：[OPERATIONS_MANUAL](OPERATIONS_MANUAL.md)、[DISASTER_RECOVERY](DISASTER_RECOVERY.md)。

---

## 1. 镜像构建与发布

- 每个可部署模块自带 `Dockerfile`；CI（`.github/workflows/maven-build.yml`）的
  `docker-build` job 用矩阵构建 **16 个镜像**（platform-* / scm-* / ecom-*）。
- 版本镜像只在**发布 tag** 上构建：`.github/workflows/release-docker.yml` 的
  release-gate 要求 tag 在 master、CI 绿、所有 pom 版本与 tag 一致（见 [RELEASE_PROCESS](../development/RELEASE_PROCESS.md)）。
- 打包注意（详见 AGENTS.md）：`spring-boot-maven-plugin` 默认 skip，部署模块要显式
  `<skip>false</skip>`；被其他模块编译依赖的服务要保留 plain jar（`<classifier>exec</classifier>`），
  Dockerfile 对应 `COPY *-exec.jar`。

## 2. 路径 A：VM + docker-compose（当前生产）

```bash
docker-compose up -d                            # 默认 profile：基础设施
docker-compose --profile ecommerce up -d        # +8 个 ecom 容器
docker compose --profile agent up -d --build    # +Agent BFF/runtime（可选）
```

- 默认 profile：Nacos、PostgreSQL（+PgBouncer）、Redis（+sentinel）、Kafka、RabbitMQ、
  Elasticsearch、Seata、XXL-Job、Sentinel、Prometheus/Grafana、SkyWalking、schema-registry、ClickHouse。
- **核心服务不在 compose 里**：gateway/auth/system/业务服务以 JVM 进程运行，
  启动顺序见 [ARCHITECTURE §6.1](../design/ARCHITECTURE.md)。
- 数据库初始化：`set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat`，
  注意 `.bat` 的 tenant_id 陷阱（见 [DATABASE_MIGRATIONS](../development/DATABASE_MIGRATIONS.md)）。
- 所有密码来自 `.env`（compose 自动加载）；**绝不**把密钥打进镜像或提交 `.env`。

## 3. 路径 B：K8s + Helm + ArgoCD

### 3.1 资产结构

| 目录 | 内容 |
|---|---|
| `deploy/k8s/` | 全量清单：核心服务 deployment/service、ecom-* 清单、agents、configmap、secrets、db-maintenance CronJob |
| `deploy/helm/scm-platform/` | Chart：`values.yaml` + dev/staging/prod 覆盖；templates（namespace/configmap/secrets） |
| `deploy/argocd/application.yaml` | ArgoCD Application（`path: deploy/k8s`，automated + prune + selfHeal） |

### 3.2 Helm 要点

- `values.yaml` 的 `image.repository` 与 `env.*`（nacos/db/redis）按环境覆盖。
- **`secrets.jwtSecret` 故意留空**，`templates/secrets.yaml` 用 `required()` 强制安装时提供：

```bash
helm install scm-platform deploy/helm/scm-platform \
  --set secrets.dbPassword=... --set secrets.jwtSecret=$(openssl rand -base64 64)
```

- k8s Secret 清单里的占位值（如 `changeme`）会被服务启动守卫拒绝，这是刻意设计
  （见 [SECRETS_AND_STARTUP_GUARDS](../security/SECRETS_AND_STARTUP_GUARDS.md)）。

### 3.3 ArgoCD

- `deploy/argocd/application.yaml` 的 `repoURL` 是占位符 `https://github.com/your-org/scm-platform.git`，
  集群接入前必须替换为真实仓库地址。
- 同步策略：automated / prune / selfHeal / retry(5, 指数退避)；namespace `scm-prod`。

### 3.4 辅助资产

- `deploy/istio/`：服务网格配置（流量治理语义见 [SERVICE_MESH](SERVICE_MESH.md)）。
- `deploy/chaos/`：混沌实验清单（配合 [MULTI_AZ](MULTI_AZ.md) 做故障演练）。
- `deploy/waf/`、`deploy/pgbouncer/`、`deploy/redis/`、`deploy/postgresql/`：中间件加固与连接池配置。

## 4. 发布验证清单

1. `GET :8761/actuator/health` 各服务 `UP` 且 Nacos 已注册。
2. `platform-system` 先于业务服务就绪（权限解析依赖 Dubbo）。
3. 审计链路：观察 `security_audit_delivery_failed_total` 为 0。
4. 权限防护：任一受保护端点匿名访问应 401/403。
5. ecom 服务按库归档：member→db_user、payment→db_finance、mall/order-center/live→db_order、
   fulfillment→db_warehouse。

## 5. 常见坑

- 端口冲突：`scripts/ci/check_port_conflicts.py` 会拦截，历史冲突修正见 AGENTS.md 端口表。
- 网关 8761 被 schema-registry 占用过（现 schema-registry 宿主端口为 18081）。
- Grafana 宿主端口 13000；Alertmanager 宿主端口 9094；Redis 不在宿主暴露。
