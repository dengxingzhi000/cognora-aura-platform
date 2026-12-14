# 测试策略总览

> 平台测试分四层：单元测试、契约测试、租户隔离测试、CI 门禁。
> 覆盖率门槛详见 [COVERAGE_GATE](COVERAGE_GATE.md)；本文讲"测什么、在哪跑、怎么跑"。

---

## 1. 分层与覆盖对象

| 层 | 位置 | 覆盖对象 |
|---|---|---|
| 单元测试 | 各模块 `src/test/java` | 领域服务、状态机、工具类 |
| 契约测试 | 服务模块 `*ContractTest` | 跨服务 HTTP/签名契约（改契约先改测试） |
| 租户隔离测试 | platform/common/core、各业务服务 | 租户 SQL 改写、上下文传播 |
| CI 门禁 | `.github/workflows/maven-build.yml` | 全量构建 + 覆盖率 + 代码质量 + 安全扫描 |

## 2. 契约测试（关键清单）

| 测试 | 锁定的契约 |
|---|---|
| `OrderPaidNotificationContractTest`（ecom-payment） | 支付→订单中心的已支付通知：签名、`paidAmount`/`transactionId` 必填 |
| `OrderCenterPaymentContractTest`（ecom-order-center） | 接收侧同上；旧口径（不带金额/交易号）必须失败 |
| `AuditControllerContractTest`（platform-audit） | 审计写入通道的签名/幂等/拒绝语义 |
| `PaymentDubboServiceContractTest` | 支付 Dubbo 接口兼容性 |
| `AuthorizationContractTest` | 权限解析与拒绝语义（含 503 降级规则） |
| `FinanceOpenApiCurrencyContractTest` | 财务金额/币种的 OpenAPI 表达 |
| `JwtUtilsTokenSizeTest` | token 不得内嵌权限清单（超 4KB 上限即失败） |
| `RuntimeRequestSignerTest`（platform-agent） | HMAC-SHA256-V3 固定向量（与 Python runtime 逐字节一致） |

改契约的顺序：**先改测试 → 两侧服务同步改 → 联调**。

## 3. 覆盖率门禁

- 父 POM：`jacoco.skip=true` 默认跳过；阈值 `jacoco.line.minimum=0.70`、
  `jacoco.branch.minimum=0.60`。
- 本地启用：`mvn verify -Djacoco.skip=false -f com.scm.parent/pom.xml`。
- CI 由 `coverage-gate` job 强制执行；`-pl` 路径相对 `com.scm.parent/`
  （如 `-pl ../scm/order/service`）。

## 4. 本地常用命令

```bash
# 单模块测试
mvn test -pl ../scm/order/service -f com.scm.parent/pom.xml
# 指定测试类
mvn test -pl ../scm/order/service -Dtest=OrderServiceTest -f com.scm.parent/pom.xml
# 覆盖率打开
mvn verify -Djacoco.skip=false -f com.scm.parent/pom.xml
```

## 5. CI job 参照

`build`（模块矩阵测试）→ `coverage-gate` / `code-quality` / `security-scan`，
PR 上另有 `docker-build` 验证可构建；发布 tag 走 release 流水线
（见 [RELEASE_PROCESS](RELEASE_PROCESS.md)）。

## 6. 约定

1. 新增跨服务调用：必须同时提交契约测试（两侧或至少接收侧）。
2. 修 bug：先加回归测试再修。
3. 涉及租户上下文的新异步执行器：必须用 `tenantAwareTaskExecutor` 或在测试里验证
   `TenantContextHolder.executeInTenantContext` 传播，否则 CI 的租户隔离测试会漏掉这类缺陷。
