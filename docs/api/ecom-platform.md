# 电商层接口清单（ecom-*）

- 覆盖服务：`ecom-member`(8302)、`ecom-mall`(8301)、`ecom-promotion`(8303)、
  `ecom-payment`(8304)、`ecom-order-center`(8305)、`ecom-fulfillment`(8306)、
  `ecom-search`(8307)、`ecom-analytics`(8308)、`ecom-live`(8309)
- 认证：Bearer JWT（`Authorization` 头），网关统一校验；服务间调用走 Dubbo / HMAC-SHA256-V3。
- 网关访问：每个服务通过 Nacos 发现定位器以 `/<service-id>/**` 暴露
  （`/ecom-member/api/v1/**` 等），`StripPrefix` 由定位器完成；历史前缀
  `/scm-member/**` 只在 `cognora.gateway.prefix-aliases.enabled=true` 时生效。
- 时间字段：`createdAt` / `updatedAt` / `paidAt` 等为 ISO-8601（`yyyy-MM-dd'T'HH:mm:ss`），
  日期型（`reconDate`、`birthday`）为 `yyyy-MM-dd`。
- 金额：`DECIMAL` 以 JSON number 返回，不做字符串化。
- 分页：统一返回 MyBatis-Plus 的 `Page<T>` 结构（`records` / `total` / `current` / `size` / `pages`），
  不像 `platform-*` 那样包一层 `ApiResponse`。

> 说明：本节为手写清单。`docs/api/openapi-ecom-*.json` 需要服务实际启动后由
> `node scripts/api/fetch-openapi.mjs <host> --out docs/api` 抓取，仓库内暂未入库。

## 鉴权口径（重要）

- `ApiAccessControlFilter` 的 `exemptPaths` 覆盖了 `/api/v1/mall/cart/**`、`/api/v1/mall/reviews/**`、
  `/api/v1/members/**`、`/api/v1/promotions/**`、`/api/v1/payments/*` 等**买家自助**前缀。
  这些端点**不挂** `@PreAuthorize`，身份以登录态为准，写操作靠 `OwnershipGuard` 校验归属
  （例如只能改自己的购物车、地址、积分、券）。
- 管理端端点按 URL 登记在权限目录（`scripts/db/seed/019`、`020`、`036`），
  与 `@PreAuthorize` 的权限码一一对应；新增端点必须同时改两处。
- 电商层全部写操作带 `@AuditLog(businessType=..., riskLevel=...)`，`businessType` 取值：
  `MALL` / `PROMOTION` / `PAYMENT` / `ORDER_CENTER` / `FULFILLMENT` / `SEARCH` / `ANALYTICS`。

---

## ecom-member（8302，db_user）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/members/page` | 会员分页（关键字/等级/状态） | 管理端 |
| POST | `/api/v1/members/register` | 会员注册（重复注册返回已有会员） | 自助 |
| GET | `/api/v1/members/{userId}` | 会员档案 | 本人 |
| PUT | `/api/v1/members/{userId}` | 更新昵称/头像/性别/生日 | 本人 |
| PUT | `/api/v1/members/{userId}/level` | 调整会员等级 | 管理端 |
| GET | `/api/v1/members/{userId}/addresses` | 收货地址列表 | 本人 |
| POST | `/api/v1/members/{userId}/addresses` | 新增收货地址 | 本人 |
| PUT | `/api/v1/members/{userId}/addresses/{addressId}` | 更新地址 | 本人 |
| PUT | `/api/v1/members/{userId}/addresses/{addressId}/default` | 设为默认地址 | 本人 |
| DELETE | `/api/v1/members/{userId}/addresses/{addressId}` | 删除地址 | 本人 |
| GET | `/api/v1/members/{userId}/points` | 积分余额 | 本人 |
| GET | `/api/v1/members/{userId}/points/log` | 积分流水 | 本人 |
| POST | `/api/v1/members/{userId}/points/add` | 加积分 | 本人/管理端 |
| POST | `/api/v1/members/{userId}/points/deduct` | 扣积分 | 本人/管理端 |

## ecom-mall（8301，db_order）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/mall/cart` | 购物车列表 | 本人 |
| POST | `/api/v1/mall/cart` | 加入购物车 | 本人 |
| PUT | `/api/v1/mall/cart/{cartItemId}` | 修改数量 | 本人 |
| DELETE | `/api/v1/mall/cart/{cartItemId}` | 移除商品 | 本人 |
| DELETE | `/api/v1/mall/cart/clear` | 清空购物车 | 本人 |
| POST | `/api/v1/mall/reviews` | 发表评价 | 本人 |
| GET | `/api/v1/mall/products/{productId}/reviews` | 商品评价分页 | 公开读 |
| DELETE | `/api/v1/mall/reviews/{reviewId}` | 删除自己的评价 | 本人 |
| GET | `/api/v1/mall/reviews/{reviewId}/replies` | 评价回复列表 | 公开读 |
| POST | `/api/v1/mall/reviews/{reviewId}/replies` | 卖家回复评价 | 管理端（免权限码，走登录态） |
| DELETE | `/api/v1/mall/reviews/{reviewId}/replies/{replyId}` | 删除回复 | 管理端（同上） |
| GET | `/api/v1/mall/favorites/page` | 我的收藏分页 | 本人 |
| POST | `/api/v1/mall/favorites/toggle/{productId}` | 收藏/取消收藏 | 本人 |
| GET | `/api/v1/mall/favorites/{productId}/status` | 收藏状态 | 本人 |
| DELETE | `/api/v1/mall/favorites/{productId}` | 取消收藏 | 本人 |
| GET | `/api/v1/mall/history/page` | 浏览足迹分页 | 本人 |
| POST | `/api/v1/mall/history` | 上报浏览（同商品保留最新） | 本人 |
| DELETE | `/api/v1/mall/history` | 清空足迹 | 本人 |
| POST | `/api/v1/mall/sellers` | 卖家入驻 | `mall:seller:create` |
| GET | `/api/v1/mall/sellers/page` | 卖家分页（名称/状态） | `mall:seller:page` 或 `mall:seller:view` |
| GET | `/api/v1/mall/sellers/{sellerId}` | 卖家档案 | `mall:seller:view` 或 `mall:seller:page` |
| GET | `/api/v1/mall/shops/page` | 店铺分页 | `mall:shop:page` |
| GET | `/api/v1/mall/shops/seller/{sellerId}` | 卖家名下店铺 | `mall:shop:list-by-seller` |
| GET | `/api/v1/mall/shops/detail/{id}` | 店铺详情 | `mall:shop:view` |
| POST | `/api/v1/mall/shops` | 新建店铺 | `mall:shop:create` |
| PUT | `/api/v1/mall/shops/{id}` | 更新店铺 | `mall:shop:update` |
| DELETE | `/api/v1/mall/shops/{id}` | 删除店铺 | `mall:shop:delete` |
| GET | `/api/v1/mall/product-display/page` | 展示位分页 | `mall:display:page` |
| GET | `/api/v1/mall/product-display/product/{productId}` | 商品展示副本 | 公开读 |
| POST | `/api/v1/mall/product-display` | 按商品幂等维护展示位 | `mall:display:upsert` |
| POST | `/api/v1/mall/product-display/stats/{productId}` | 刷新评分/评论/销量聚合 | `mall:display:refresh-stats` |
| DELETE | `/api/v1/mall/product-display/{id}` | 删除展示位（下架请置 status=0） | `mall:display:delete` |
| GET | `/api/v1/mall/member-activity/favorites/page` | 后台按用户查收藏（userId 可空） | `mall:favorite:page` |
| GET | `/api/v1/mall/member-activity/history/page` | 后台按用户查浏览足迹（userId 可空） | `mall:history:page` |

> 收藏/足迹的买家自助接口（`/api/v1/mall/favorites/**`、`/api/v1/mall/history/**`）在豁免清单内，
> 身份只取登录态并强制「仅本人」；后台跨用户核对走上面的 `member-activity` 只读端点。

## ecom-promotion（8303，db_promotion）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/promotions/coupons/page` | 优惠券分页 | 管理端 |
| POST | `/api/v1/promotions/coupons/issue` | 发券（模板库存原子扣减） | 管理端 |
| POST | `/api/v1/promotions/coupons/verify` | 校验券可用性 | 本人 |
| POST | `/api/v1/promotions/coupons/use` | 核销券（同订单幂等） | 本人 |
| GET | `/api/v1/promotions/coupons/user/{userId}` | 我的券 | 本人 |
| GET | `/api/v1/promotions/coupon-templates/page` | 优惠券模板分页 | 管理端 |
| GET | `/api/v1/promotions/coupon-templates/{id}` | 模板详情 | 管理端 |
| POST | `/api/v1/promotions/coupon-templates` | 新建模板（发券前必建） | 管理端 |
| PUT | `/api/v1/promotions/coupon-templates/{id}` | 更新模板（总量不得小于已发） | 管理端 |
| DELETE | `/api/v1/promotions/coupon-templates/{id}` | 删除模板（已发券禁删） | 管理端 |
| GET | `/api/v1/promotions/flash-sales/page` | 秒杀场次分页 | 管理端 |
| GET | `/api/v1/promotions/flash-sales/{id}` | 秒杀场次详情 | 管理端 |
| POST | `/api/v1/promotions/flash-sales` | 新建秒杀场次（默认停用） | 管理端 |
| PUT | `/api/v1/promotions/flash-sales/{id}` | 更新场次（库存不得小于已售） | 管理端 |
| PUT | `/api/v1/promotions/flash-sales/{id}/status` | 启动/停用场次 | 管理端 |
| DELETE | `/api/v1/promotions/flash-sales/{id}` | 删除场次 | 管理端 |
| GET | `/api/v1/promotions/flash-sales/active` | 进行中的秒杀 | 公开读 |
| POST | `/api/v1/promotions/flash-sales/check-stock` | 秒杀库存检查 | 本人 |
| POST | `/api/v1/promotions/flash-sales/purchase` | 秒杀下单扣减 | 本人 |
| POST | `/api/v1/promotions/groups` | 开团 | 本人 |
| POST | `/api/v1/promotions/groups/{groupBuyId}/join` | 参团 | 本人 |
| GET | `/api/v1/promotions/groups/{groupBuyId}` | 拼团详情 | 公开读 |
| GET | `/api/v1/promotions/groups/{groupBuyId}/members` | 参团成员 | 公开读 |
| GET | `/api/v1/promotions/bundles/page` | 套餐分页 | 管理端 |
| GET | `/api/v1/promotions/bundles/{id}/items` | 套餐明细 | 公开读 |
| POST | `/api/v1/promotions/bundles` | 新建套餐（含明细） | 管理端 |
| PUT | `/api/v1/promotions/bundles/{id}` | 更新套餐 | 管理端 |
| PUT | `/api/v1/promotions/bundles/{id}/items` | 覆盖套餐明细 | 管理端 |
| DELETE | `/api/v1/promotions/bundles/{id}` | 删除套餐 | 管理端 |
| GET | `/api/v1/promotions/tiered-pricing/page` | 阶梯价分页 | 管理端 |
| GET | `/api/v1/promotions/tiered-pricing/product/{productId}` | 商品阶梯档位 | 公开读 |
| GET | `/api/v1/promotions/tiered-pricing/quote` | 阶梯价试算（productId、quantity、fallbackPrice） | 公开读 |
| POST | `/api/v1/promotions/tiered-pricing` | 新建阶梯价 | 管理端 |
| PUT | `/api/v1/promotions/tiered-pricing/{id}` | 更新阶梯价档位 | 管理端 |
| DELETE | `/api/v1/promotions/tiered-pricing/{id}` | 删除阶梯价 | 管理端 |
| GET | `/api/v1/promotions/recommendations/page` | 推荐曝光分页 | 管理端 |
| POST | `/api/v1/promotions/recommendations` | 上报曝光 | 本人 |
| POST | `/api/v1/promotions/recommendations/{logId}/click` | 回填点击 | 本人 |
| GET | `/api/v1/promotions/recommendations/top` | 热门召回（按最近曝光去重） | 本人 |
| GET | `/api/v1/promotions/ab-tests/page` | 实验分页 | 管理端 |
| POST | `/api/v1/promotions/ab-tests` | 新建实验 | 管理端 |
| PUT | `/api/v1/promotions/ab-tests/{id}` | 更新实验配置（名称/变体/流量/时间窗/状态） | 管理端 |
| PUT | `/api/v1/promotions/ab-tests/{id}/status` | 启动/停止 | 管理端 |
| POST | `/api/v1/promotions/ab-tests/{id}/assign` | 命中变体（幂等分流） | 本人 |
| GET | `/api/v1/promotions/ab-tests/{id}/assignments/{userId}` | 查询分流结果 | 本人 |

> `promotions/**` 整段在网关豁免清单内，管理端端点只保留审计注解，权限码不生效。

## ecom-payment（8304，db_finance）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/payments/page` | 支付单分页 | `payment:payment:page` |
| POST | `/api/v1/payments/create` | 创建支付单 | 自助（免权限码） |
| GET | `/api/v1/payments/{paymentNo}` | 支付单详情 | `order:payment:view` |
| POST | `/api/v1/payments/{paymentNo}/cancel` | 取消支付 | 本人 |
| POST | `/api/v1/payments/callback/alipay` | 支付宝回调（RSA2 验签） | 渠道直连 |
| POST | `/api/v1/payments/callback/wechat` | 微信支付回调（v3 验签） | 渠道直连 |
| GET | `/api/v1/payments/refunds/page` | 退款单分页 | `payment:refund:page` |
| POST | `/api/v1/payments/refunds` | 申请退款 | 本人 |
| GET | `/api/v1/payments/refunds/{refundNo}` | 退款详情 | 本人 |
| POST | `/api/v1/payments/refunds/{refundNo}/approve` | 审核通过退款 | `payment:refund:approve-refund` |
| POST | `/api/v1/payments/refunds/{refundNo}/reject` | 驳回退款 | `payment:refund:reject-refund` |
| GET | `/api/v1/payment-channels/page` | 渠道配置分页（密钥不回显） | `payment:channel:page` |
| GET | `/api/v1/payment-channels/detail/{id}` | 渠道配置详情 | `payment:channel:view` |
| POST | `/api/v1/payment-channels` | 新建渠道配置 | `payment:channel:create` |
| PUT | `/api/v1/payment-channels/{id}` | 更新渠道配置（未传密钥保持原值） | `payment:channel:update` |
| DELETE | `/api/v1/payment-channels/{id}` | 删除渠道配置 | `payment:channel:delete` |
| GET | `/api/v1/payment-reconciliations/page` | 对账分页（channel、from、to） | `payment:reconciliation:page` |
| GET | `/api/v1/payment-reconciliations/date/{reconDate}` | 按日期查各渠道对账 | `payment:reconciliation:list-by-date` |
| POST | `/api/v1/payment-reconciliations` | 录入对账（日期+渠道幂等覆盖） | `payment:reconciliation:create` |
| DELETE | `/api/v1/payment-reconciliations/{id}` | 删除对账汇总 | `payment:reconciliation:delete` |

> 渠道配置与对账挂在 `/api/v1/payment-channels`、`/api/v1/payment-reconciliations`：
> `/api/v1/payments/*` 在豁免清单内，管理端端点若复用该前缀会既无法挂权限注解，
> 又会与 `/api/v1/payments/{id}/status` 一类模板产生运行时候选码冲突。

## ecom-order-center（8305，db_order）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/orders/page` | 订单分页 | 管理端 |
| POST | `/api/v1/orders` | 创建统一订单 | 自助 |
| GET | `/api/v1/orders/{orderNo}` | 订单详情 | 本人/管理端 |
| POST | `/api/v1/orders/{orderNo}/cancel` | 取消订单 | 本人/管理端 |
| POST | `/api/v1/orders/{orderNo}/pay` | 服务间支付回执（HMAC 通道） | 内部调用 |
| POST | `/api/v1/orders/{orderNo}/ship` | 发货 | 管理端 |
| POST | `/api/v1/orders/{orderNo}/deliver` | 签收 | 管理端 |
| POST | `/api/v1/orders/{orderNo}/confirm` | 确认收货 | 本人 |
| GET | `/api/v1/orders/{orderNo}/items` | 订单明细（商品行） | `order-center:item:list` 或 `order:order:get-items` |
| GET | `/api/v1/orders/{orderNo}/payments` | 订单支付记录 | `order-center:payment:list` |
| POST | `/api/v1/orders/{orderNo}/payments` | 登记支付记录 | `order-center:payment:record` |
| GET | `/api/v1/orders/{orderNo}/logistics` | 订单运单 | `order-center:logistics:list` |
| POST | `/api/v1/orders/{orderNo}/logistics` | 登记运单 | `order-center:logistics:record` |
| GET | `/api/v1/orders/{orderNo}/history` | 状态流转历史 | `order-center:history:list` |
| POST | `/api/v1/orders/{orderNo}/history` | 追加状态流转 | `order-center:history:append` |
| GET | `/api/v1/orders/{orderNo}/events` | 订单事件（按版本升序） | `order-center:event:list` |
| GET | `/api/v1/orders/events/page` | 订单事件分页 | `order-center:event:page` |
| POST | `/api/v1/orders/{orderNo}/events` | 追加事件（eventId 幂等） | `order-center:event:append` |
| GET | `/api/v1/orders/{orderNo}/splits` | 子单列表 | `order-center:split:list` |
| GET | `/api/v1/orders/splits/page` | 拆单分页 | `order-center:split:page` |
| POST | `/api/v1/orders/{orderNo}/splits` | 登记拆单 | `order-center:split:create` |

## ecom-fulfillment（8306，db_warehouse）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/fulfillments/page` | 履约单分页 | 管理端 |
| POST | `/api/v1/fulfillments` | 创建履约单 | 管理端 |
| GET | `/api/v1/fulfillments/{fulfillmentNo}` | 履约单详情 | 管理端 |
| POST | `/api/v1/fulfillments/{fulfillmentNo}/pick` | 拣货 | 管理端 |
| POST | `/api/v1/fulfillments/{fulfillmentNo}/pack` | 打包 | 管理端 |
| POST | `/api/v1/fulfillments/{fulfillmentNo}/ship` | 发货 | 管理端 |
| POST | `/api/v1/fulfillments/{fulfillmentNo}/deliver` | 签收 | 管理端 |
| POST | `/api/v1/fulfillments/{fulfillmentNo}/cancel` | 取消履约 | 管理端 |
| POST | `/api/v1/fulfillments/tracking` | 记录轨迹 | 管理端 |
| GET | `/api/v1/fulfillments/tracking/{trackingNo}` | 按运单号查轨迹 | 管理端 |
| GET | `/api/v1/fulfillments/{fulfillmentNo}/tracking` | 按履约单查轨迹 | 管理端 |
| GET | `/api/v1/fulfillments/{fulfillmentNo}/tracking/latest` | 最新轨迹 | 管理端 |
| GET | `/api/v1/fulfillments/3pl/configs/page` | 3PL 配置分页 | `fulfillment:3pl:page-configs` |
| POST | `/api/v1/fulfillments/3pl/configs` | 新建 3PL 配置 | `fulfillment:3pl:create-config` |
| PUT | `/api/v1/fulfillments/3pl/configs/{id}` | 更新 3PL 配置 | `fulfillment:3pl:update-config` |
| DELETE | `/api/v1/fulfillments/3pl/configs/{id}` | 删除 3PL 配置 | `fulfillment:3pl:delete-config` |
| GET | `/api/v1/fulfillments/3pl/orders/page` | 3PL 委托单分页 | `fulfillment:3pl:page-orders` |
| POST | `/api/v1/fulfillments/3pl/orders` | 登记 3PL 委托单 | `fulfillment:3pl:create-order` |
| PUT | `/api/v1/fulfillments/3pl/orders/{id}` | 更新 3PL 委托单（回填单号/费用、推进状态） | `fulfillment:3pl:update-order` |
| DELETE | `/api/v1/fulfillments/3pl/orders/{id}` | 删除 3PL 委托单 | `fulfillment:3pl:delete-order` |
| GET | `/api/v1/fulfillments/dropship/configs/page` | 代销配置分页 | `fulfillment:dropship:page-configs` |
| POST | `/api/v1/fulfillments/dropship/configs` | 新建代销配置 | `fulfillment:dropship:create-config` |
| PUT | `/api/v1/fulfillments/dropship/configs/{id}` | 更新代销配置 | `fulfillment:dropship:update-config` |
| DELETE | `/api/v1/fulfillments/dropship/configs/{id}` | 删除代销配置 | `fulfillment:dropship:delete-config` |
| GET | `/api/v1/fulfillments/dropship/orders/page` | 代销委托单分页 | `fulfillment:dropship:page-orders` |
| POST | `/api/v1/fulfillments/dropship/orders` | 登记代销委托单 | `fulfillment:dropship:create-order` |
| PUT | `/api/v1/fulfillments/dropship/orders/{id}` | 更新代销委托单（回填单号、推进状态） | `fulfillment:dropship:update-order` |
| DELETE | `/api/v1/fulfillments/dropship/orders/{id}` | 删除代销委托单 | `fulfillment:dropship:delete-order` |
| GET | `/api/v1/fulfillments/routing-rules/page` | 路由规则分页 | `fulfillment:routing:page` |
| GET | `/api/v1/fulfillments/routing-rules/active` | 生效规则 | `fulfillment:routing:list-active` |
| POST | `/api/v1/fulfillments/routing-rules` | 新建规则 | `fulfillment:routing:create` |
| PUT | `/api/v1/fulfillments/routing-rules/{id}` | 更新规则 | `fulfillment:routing:update` |
| DELETE | `/api/v1/fulfillments/routing-rules/{id}` | 删除规则 | `fulfillment:routing:delete` |
| POST | `/api/v1/fulfillments/routing-rules/resolve` | 路由试算（按优先级取仓，条件求值待接入） | 自助 |

## ecom-search（8307，Elasticsearch）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/v1/search/products` | 商品搜索（租户隔离） | 公开读 |
| GET | `/api/v1/search/products/{productId}/similar` | 相似商品 | 公开读 |
| GET | `/api/v1/search/products/personalized/{userId}` | 个性化推荐结果 | 本人 |
| POST | `/api/v1/search/index/products` | 批量建索引 | 管理端 |
| POST | `/api/v1/search/index/reindex` | 全量重建索引 | 管理端 |
| POST | `/api/v1/search/index/product` | 单商品建索引 | 管理端 |
| DELETE | `/api/v1/search/index/products/{productId}` | 删除索引 | 管理端 |
| DELETE | `/api/v1/search/index/product/{productId}` | 删除索引（兼容旧路径） | 管理端 |

## ecom-analytics（8308，ClickHouse + db_analytics）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET/POST/PUT/DELETE | `/api/v1/analytics/datasets/**` | 数据集与字段（分页、按编码查、增删改） |
| GET/POST/PUT/DELETE | `/api/v1/analytics/metrics/**` | 指标定义维护 |
| GET/POST/PUT/DELETE | `/api/v1/analytics/dimensions/**` | 维度定义维护 |
| GET/POST/PUT/DELETE | `/api/v1/analytics/lineage/**` | 血缘登记、上下游查询 |
| GET/POST/PUT/DELETE | `/api/v1/analytics/quality/rules/**` | 质量规则与执行结果 |
| POST | `/api/v1/analytics/query` | 受控 SQL 查询（数据集 + 维度 + 指标 + 行权限注入） |

## ecom-live（8309，db_order — `flyway_history_live`）

直播域：直播间、小黄车商品链接、礼物目录、打赏流水、直播评价与互动消息（6 张 `live_*` 表，
与 ecom-mall / ecom-order-center 共用 db_order）。

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/v1/live/rooms/page` | 直播间分页 |
| GET | `/api/v1/live/rooms/detail/{id}`、`/rooms/{roomId}/detail` | 直播间详情 |
| POST/PUT/DELETE | `/api/v1/live/rooms`、`/rooms/{id}` | 直播间维护 |
| POST | `/api/v1/live/rooms/{id}/start`、`/rooms/{id}/end` | 开播 / 下播 |
| POST | `/api/v1/live/rooms/{roomId}/view`、`/rooms/{roomId}/like` | 观看/点赞计数 |
| GET/POST | `/api/v1/live/rooms/{roomId}/messages` | 互动消息 |
| POST | `/api/v1/live/rooms/{roomId}/ws-ticket` | 签发实时通道 WS 票据（买家自助：需 JWT、免权限码，登记在 `exemptPaths`） |
| POST | `/api/v1/live/rooms/{roomId}/messages/internal` | 服务间 HMAC 内部通道：写入实时互动消息（无用户 JWT；登记在 `internalSignaturePaths` 与 `permitAll`，不登记权限码） |
| GET | `/api/v1/live/rooms/{roomId}/products/page` | 小黄车商品分页 |
| POST | `/api/v1/live/rooms/{roomId}/products` | 加商品到小黄车 |
| PUT/DELETE | `/api/v1/live/live-products/{id}` | 维护商品链接 |
| POST | `/api/v1/live/live-products/{id}/pin` | 置顶讲解 |
| POST | `/api/v1/live/live-products/{id}/click` | 商品点击计数 |
| GET | `/api/v1/live/gifts/page`、`/gift-catalog` | 打赏流水分页 / 礼物目录 |
| POST/PUT/DELETE | `/api/v1/live/gifts`、`/gifts/{id}` | 礼物目录维护 |
| POST | `/api/v1/live/rooms/{roomId}/tips` | 发起打赏 |
| POST | `/api/v1/live/tips/{tipNo}/paid` | 打赏支付完成回调标记 |
| GET | `/api/v1/live/tips/{tipNo}`、`/tips/page`、`/rooms/{roomId}/tips/rank` | 打赏查询 / 榜单 |
| GET/POST/DELETE | `/api/v1/live/rooms/{roomId}/reviews`、`/reviews/{id}` | 直播评价 |
| GET | `/api/v1/live/reviews/page` | 评价后台分页 |
| POST | `/api/v1/live/reviews/{id}/moderate`、`/reviews/{id}/reply` | 审核 / 回复 |

> ecom-live 走 `flyway_history_live` 独立迁移历史；网关经 Nacos 定位器以
> `/ecom-live/api/v1/live/**` 暴露。
> 管理台前端已按此前缀对接（`/ecommerce/live-rooms`、`/live-products`、`/live-gifts`、`/live-reviews`、`/live-tips`）；
> 网关 `security.signature.whitelist` 必须包含 `/ecom-live/**`，否则浏览器调用会被验签过滤成 401。
> 直播实体主键是 18 位雪花 ID，超出 JS 安全整数范围，已用 `@JsonSerialize(ToStringSerializer)` 按字符串返回；
> 买家侧直播间页面在 `/shop/live/{id}`（弹幕轮询 + 打赏下单/状态轮询）。

---

## 变更记录

| 日期 | 内容 |
|------|------|
| 2026-12-24 | 补入 `ecom-live` 实时通道 Phase 1 端点：`POST /rooms/{roomId}/ws-ticket`（买家自助，需 JWT、免权限码）与 `POST /rooms/{roomId}/messages/internal`（服务间 HMAC 内部接口） |
| 2026-12-14 | 补入 `ecom-live`（8309 直播域）端点清单，服务清单 8→9 |
| 2026-12-11 | 补第二批管理端缺口：卖家分页、收藏/足迹后台跨用户分页、订单明细、优惠券模板 CRUD、秒杀场次管理；新增 `043_ecom_admin_permissions_batch2.sql` |
| 2026-12-10 | 补入 23 张空表对应端点（店铺/展示位/评价回复/收藏足迹、套餐/阶梯价/推荐/AB、渠道配置/对账、订单子资源、3PL/代销/路由），并新增 `036_ecom_admin_permissions.sql` |
