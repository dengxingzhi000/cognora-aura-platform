# UTF-8 Mojibake Report

Files with corrupted Chinese comments / strings (double-encoded: UTF-8 bytes read as GBK, re-saved as UTF-8).

> **These cannot be recovered automatically.** The original Chinese was overwritten. Per AGENTS.md, do not try to "repair" them — leave the lines alone unless you are rewriting the comment anyway.

> **Update 2026-12-29 — the original text IS in git history.** The corruption came from the `2eb93731` directory
> migration plus the `72de5bed` GBK→UTF-8 pass, so every file that existed before it has a clean version at
> `2eb93731^` under the old `scm-system/service/src/main/java/com/frog/system/...` path (older still: `81fa19bf`,
> `07e54dae`, `05f5914f`). Restore the original comment text from that commit instead of rewriting it by guesswork;
> files added after the migration have no history and must be rewritten from the code's meaning. Caveat: the GB18030
> mis-decoding swallowed ASCII spaces and punctuation, so a restored line can read slightly differently from the
> damaged source — check the diff and only touch comment lines. `platform/system` is fully repaired (40 files);
> the lists below are the remaining ones as of the original scan.

**Scan date:** 2026-12-14 (paths reflect the current `com.cognora` layout; the previous report used the retired `com.scmcloud` paths).

**2285 .java files scanned in `platform/ scm/ ecom/ lms/` (target/ excluded).**

**194 files contain mojibake characters** (1782 total occurrences).

## lms/tms (4 files)

- `lms/tms/api/src/main/java/com/cognora/lms/logistics/api/LogisticsDubboService.java` — 13
- `lms/tms/service/src/main/java/com/cognora/lms/logistics/domain/entity/TmsWaybill.java` — 1
- `lms/tms/service/src/main/java/com/cognora/lms/logistics/mapper/TmsWaybillMapper.java` — 1
- `lms/tms/service/src/main/java/com/cognora/lms/logistics/service/impl/TmsWaybillServiceImpl.java` — 11

## platform/approval (5 files)

- `platform/approval/api/src/main/java/com/cognora/platform/approval/api/ApprovalDubboService.java` — 18
- `platform/approval/service/src/main/java/com/cognora/platform/approval/domain/entity/SysPermissionApproval.java` — 1
- `platform/approval/service/src/main/java/com/cognora/platform/approval/mapper/SysPermissionApprovalMapper.java` — 1
- `platform/approval/service/src/main/java/com/cognora/platform/approval/service/impl/SysPermissionApprovalServiceImpl.java` — 6
- `platform/approval/service/src/main/java/com/cognora/platform/approval/service/ISysPermissionApprovalService.java` — 1

## platform/audit (3 files)

- `platform/audit/api/src/main/java/com/cognora/platform/audit/api/AuditDubboService.java` — 8
- `platform/audit/service/src/main/java/com/cognora/platform/audit/domain/entity/SysAuditLog.java` — 1
- `platform/audit/service/src/main/java/com/cognora/platform/audit/mapper/SysAuditLogMapper.java` — 1

## platform/auth (12 files)

- `platform/auth/src/main/java/com/cognora/platform/auth/controller/WebAuthnCredentialController.java` — 2
- `platform/auth/src/main/java/com/cognora/platform/auth/domain/dto/WebauthnCredentialConverter.java` — 10
- `platform/auth/src/main/java/com/cognora/platform/auth/domain/dto/WebauthnRegistrationRequest.java` — 3
- `platform/auth/src/main/java/com/cognora/platform/auth/domain/entity/WebauthnCredential.java` — 63
- `platform/auth/src/main/java/com/cognora/platform/auth/mapper/WebauthnCredentialMapper.java` — 85
- `platform/auth/src/main/java/com/cognora/platform/auth/service/ICustomAuthorizationService.java` — 3
- `platform/auth/src/main/java/com/cognora/platform/auth/service/Impl/CustomAuthorizationServiceImpl.java` — 2
- `platform/auth/src/main/java/com/cognora/platform/auth/service/Impl/SysAuthServiceImpl.java` — 1
- `platform/auth/src/main/java/com/cognora/platform/auth/service/ISysAuthService.java` — 18
- `platform/auth/src/main/java/com/cognora/platform/auth/service/IWebauthnCredentialService.java` — 31
- `platform/auth/src/main/java/com/cognora/platform/auth/webauthn/WebAuthnConfig.java` — 23
- `platform/auth/src/main/java/com/cognora/platform/auth/webauthn/WebAuthnValidator.java` — 19

## platform/common (66 files)

- `platform/common/core/src/main/java/com/cognora/platform/common/constant/RoleConstants.java` — 15
- `platform/common/core/src/main/java/com/cognora/platform/common/domain/PageResult.java` — 1
- `platform/common/core/src/main/java/com/cognora/platform/common/response/ResultCode.java` — 5
- `platform/common/core/src/main/java/com/cognora/platform/common/tenant/quota/QuotaService.java` — 8
- `platform/common/core/src/main/java/com/cognora/platform/common/tenant/quota/QuotaUsage.java` — 2
- `platform/common/core/src/main/java/com/cognora/platform/common/tenant/quota/RequireQuotaCheck.java` — 11
- `platform/common/core/src/main/java/com/cognora/platform/common/tenant/TenantContextHolder.java` — 12
- `platform/common/core/src/main/java/com/cognora/platform/common/util/UUIDv7Util.java` — 22
- `platform/common/data/src/main/java/com/cognora/platform/common/dto/permission/ApiPermissionDTO.java` — 2
- `platform/common/data/src/main/java/com/cognora/platform/common/dto/permission/PermissionDTO.java` — 1
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/config/MybatisPlusConfig.java` — 4
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/context/DataScopeContextHolder.java` — 1
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/handler/UUIDTypeHandler.java` — 77
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/properties/MybatisPlusProperties.java` — 1
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/service/DataPermissionService.java` — 9
- `platform/common/data/src/main/java/com/cognora/platform/common/mybatisPlus/service/DefaultDataPermissionService.java` — 6
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/config/DataSyncProperties.java` — 10
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/consumer/IdempotentChecker.java` — 15
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/event/DataSyncEvent.java` — 22
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/handler/DataSyncHandler.java` — 9
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/publisher/DataSyncPublisher.java` — 14
- `platform/common/integration/src/main/java/com/cognora/platform/common/integration/sync/publisher/KafkaDataSyncPublisher.java` — 3
- `platform/common/integration/src/main/java/com/cognora/platform/common/seata/config/SeataAutoConfiguration.java` — 7
- `platform/common/monitoring/src/main/java/com/cognora/platform/common/metrics/BusinessMetrics.java` — 28
- `platform/common/monitoring/src/main/java/com/cognora/platform/common/sentinel/annotation/RateLimit.java` — 3
- `platform/common/monitoring/src/main/java/com/cognora/platform/common/sentinel/exception/SentinelExceptionHandlerStrategy.java` — 5
- `platform/common/monitoring/src/main/java/com/cognora/platform/common/trace/annotation/BusinessTrace.java` — 7
- `platform/common/security/core/src/main/java/com/cognora/platform/common/web/domain/SecurityUser.java` — 2
- `platform/common/system-contract/src/main/java/com/cognora/platform/system/api/UserDubboService.java` — 6
- `platform/common/web/src/main/java/com/cognora/platform/common/log/annotation/AuditLog.java` — 7
- `platform/common/web/src/main/java/com/cognora/platform/common/log/enums/SecurityEventType.java` — 1
- `platform/common/web/src/main/java/com/cognora/platform/common/log/interceptor/LogInterceptor.java` — 4
- `platform/common/web/src/main/java/com/cognora/platform/common/log/service/ISysAuditLogService.java` — 12
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/aspect/HttpExchangeFallbackAspect.java` — 41
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/client/SysAuthServiceClient.java` — 24
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/client/SysUserServiceClient.java` — 25
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/config/RestClientHttpExchangeConfig.java` — 8
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/config/RestClientMtlsConfig.java` — 11
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/config/SentinelRestClientConfiguration.java` — 23
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/interceptor/RestClientRequestSignatureInterceptor.java` — 18
- `platform/common/web/src/main/java/com/cognora/platform/common/rest/reload/CertificateReloaderRestClient.java` — 23
- `platform/common/web/src/main/java/com/cognora/platform/common/security/annotation/EncryptField.java` — 1
- `platform/common/web/src/main/java/com/cognora/platform/common/security/config/PkceAuthorizationCodeTokenResponseClient.java` — 4
- `platform/common/web/src/main/java/com/cognora/platform/common/security/config/SecurityConfig.java` — 6
- `platform/common/web/src/main/java/com/cognora/platform/common/security/config/SecurityFilterProperties.java` — 7
- `platform/common/web/src/main/java/com/cognora/platform/common/security/dto/UserDTOWithSensitive.java` — 3
- `platform/common/web/src/main/java/com/cognora/platform/common/security/filter/CachedBodyHttpServletRequest.java` — 6
- `platform/common/web/src/main/java/com/cognora/platform/common/security/filter/JwtAuthenticationFilter.java` — 8
- `platform/common/web/src/main/java/com/cognora/platform/common/security/filter/SqlInjectionFilter.java` — 5
- `platform/common/web/src/main/java/com/cognora/platform/common/security/handler/JwtAuthenticationEntryPoint.java` — 1
- `platform/common/web/src/main/java/com/cognora/platform/common/security/idempotent/Idempotent.java` — 13
- `platform/common/web/src/main/java/com/cognora/platform/common/security/idempotent/IdempotentAspect.java` — 4
- `platform/common/web/src/main/java/com/cognora/platform/common/security/properties/JwtProperties.java` — 22
- `platform/common/web/src/main/java/com/cognora/platform/common/security/properties/SecurityProperties.java` — 2
- `platform/common/web/src/main/java/com/cognora/platform/common/security/session/SessionManager.java` — 10
- `platform/common/web/src/main/java/com/cognora/platform/common/security/stepup/StepUpFilter.java` — 5
- `platform/common/web/src/main/java/com/cognora/platform/common/security/stepup/StepUpProperties.java` — 9
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/DesensitizeUtils.java` — 2
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/FilterBypassHelper.java` — 12
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/HttpServletRequestUtils.java` — 38
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/IpUtils.java` — 9
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/JwtUtils.java` — 27
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/PasswordUtils.java` — 2
- `platform/common/web/src/main/java/com/cognora/platform/common/security/util/TotpUtils.java` — 12
- `platform/common/web/src/main/java/com/cognora/platform/common/uaa/config/AuthorizationServerConfig.java` — 8
- `platform/common/web/src/main/java/com/cognora/platform/common/uaa/service/CustomUserDetailsService.java` — 2

## platform/gateway (9 files)

- `platform/gateway/src/main/java/com/cognora/platform/gateway/config/ApiSignatureConfiguration.java` — 4
- `platform/gateway/src/main/java/com/cognora/platform/gateway/config/SecurityConfigurationValidator.java` — 14
- `platform/gateway/src/main/java/com/cognora/platform/gateway/security/IdentityTokenEncoder.java` — 2
- `platform/gateway/src/main/java/com/cognora/platform/gateway/support/ip/ClientIpResolver.java` — 1
- `platform/gateway/src/main/java/com/cognora/platform/gateway/support/ip/IpSubnet.java` — 2
- `platform/gateway/src/main/java/com/cognora/platform/gateway/util/CachedBodyRequestDecorator.java` — 1
- `platform/gateway/src/main/java/com/cognora/platform/gateway/util/RequestSignatureCalculator.java` — 4
- `platform/gateway/src/main/java/com/cognora/platform/gateway/util/SignatureAlgorithm.java` — 15
- `platform/gateway/src/main/java/com/cognora/platform/gateway/util/SignatureAlgorithmRegistry.java` — 3

## platform/inventory (8 files)

- `platform/inventory/api/src/main/java/com/cognora/platform/inventory/api/InventoryDubboService.java` — 10
- `platform/inventory/api/src/main/java/com/cognora/platform/inventory/api/InventoryTccService.java` — 35
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/dto/InventoryAdjustRequest.java` — 5
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/dto/InventoryQueryRequest.java` — 11
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/dto/InventoryResponse.java` — 6
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/dto/InventoryStatsResponse.java` — 2
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/dto/InventoryTransferRequest.java` — 1
- `platform/inventory/service/src/main/java/com/cognora/platform/inventory/InventoryServiceApplication.java` — 12

## platform/notify (3 files)

- `platform/notify/api/src/main/java/com/cognora/platform/notify/api/NotifyDubboService.java` — 1
- `platform/notify/service/src/main/java/com/cognora/platform/notify/service/impl/SysNotificationAuditServiceImpl.java` — 5
- `platform/notify/service/src/main/java/com/cognora/platform/notify/service/ISysNotificationAuditService.java` — 1

## platform/product (11 files)

- `platform/product/api/src/main/java/com/cognora/platform/product/api/ProductDubboService.java` — 14
- `platform/product/service/src/main/java/com/cognora/platform/product/config/KafkaConfig.java` — 10
- `platform/product/service/src/main/java/com/cognora/platform/product/domain/entity/ProdBrand.java` — 1
- `platform/product/service/src/main/java/com/cognora/platform/product/domain/entity/ProdCategory.java` — 1
- `platform/product/service/src/main/java/com/cognora/platform/product/domain/entity/ProdSpu.java` — 2
- `platform/product/service/src/main/java/com/cognora/platform/product/mapper/ProdBrandMapper.java` — 1
- `platform/product/service/src/main/java/com/cognora/platform/product/mapper/ProdCategoryMapper.java` — 1
- `platform/product/service/src/main/java/com/cognora/platform/product/mapper/ProdSpuMapper.java` — 2
- `platform/product/service/src/main/java/com/cognora/platform/product/search/document/ProductDocument.java` — 23
- `platform/product/service/src/main/java/com/cognora/platform/product/search/dto/ProductSearchRequest.java` — 2
- `platform/product/service/src/main/java/com/cognora/platform/product/search/repository/ProductSearchRepository.java` — 1

## platform/system (40 files)

- `platform/system/service/src/main/java/com/cognora/platform/system/domain/entity/NotificationAuditLog.java` — 1
- `platform/system/service/src/main/java/com/cognora/platform/system/domain/entity/SysDept.java` — 1
- `platform/system/service/src/main/java/com/cognora/platform/system/domain/entity/SysTempPermission.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/domain/entity/SysUserOauth.java` — 2
- `platform/system/service/src/main/java/com/cognora/platform/system/domain/entity/SysUserRole.java` — 9
- `platform/system/service/src/main/java/com/cognora/platform/system/evaluator/CustomPermissionEvaluator.java` — 12
- `platform/system/service/src/main/java/com/cognora/platform/system/event/DataSyncEventPublisher.java` — 5
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysDataPermissionRuleMapper.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysDeptMapper.java` — 21
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysRoleDataRuleMapper.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysRoleDeptMapper.java` — 12
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysRoleMapper.java` — 11
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysRolePermissionMapper.java` — 4
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysTempPermissionMapper.java` — 16
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysUserMapper.java` — 13
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysUserOauthMapper.java` — 7
- `platform/system/service/src/main/java/com/cognora/platform/system/mapper/SysUserRoleMapper.java` — 71
- `platform/system/service/src/main/java/com/cognora/platform/system/notification/NotificationService.java` — 6
- `platform/system/service/src/main/java/com/cognora/platform/system/service/command/DeptRoleCrossDatabaseCommandService.java` — 6
- `platform/system/service/src/main/java/com/cognora/platform/system/service/command/UserRoleCrossDatabaseCommandService.java` — 16
- `platform/system/service/src/main/java/com/cognora/platform/system/service/dubbo/adapter/DubboPermissionServiceAdapter.java` — 19
- `platform/system/service/src/main/java/com/cognora/platform/system/service/dubbo/UserDubboServiceImpl.java` — 5
- `platform/system/service/src/main/java/com/cognora/platform/system/service/Impl/UserDetailsServiceImpl.java` — 4
- `platform/system/service/src/main/java/com/cognora/platform/system/service/ISysDeptService.java` — 10
- `platform/system/service/src/main/java/com/cognora/platform/system/service/ISysPermissionService.java` — 34
- `platform/system/service/src/main/java/com/cognora/platform/system/service/ISysRoleService.java` — 8
- `platform/system/service/src/main/java/com/cognora/platform/system/service/query/DeptCrossDatabaseQueryService.java` — 24
- `platform/system/service/src/main/java/com/cognora/platform/system/service/query/PermissionCrossDatabaseQueryService.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/service/query/RoleCrossDatabaseQueryService.java` — 34
- `platform/system/service/src/main/java/com/cognora/platform/system/service/query/UserCrossDatabaseQueryService.java` — 55
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/executor/DeptSyncExecutor.java` — 14
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/executor/RoleSyncExecutor.java` — 4
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/executor/UserSyncExecutor.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/handler/DeptSyncHandler.java` — 3
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/handler/RoleSyncHandler.java` — 2
- `platform/system/service/src/main/java/com/cognora/platform/system/sync/handler/UserSyncHandler.java` — 9
- `platform/system/service/src/test/java/com/cognora/platform/system/service/command/DeptRoleCrossDatabaseCommandServiceTest.java` — 3
- `platform/system/service/src/test/java/com/cognora/platform/system/service/command/UserRoleCrossDatabaseCommandServiceTest.java` — 2
- `platform/system/service/src/test/java/com/cognora/platform/system/service/query/DeptCrossDatabaseQueryServiceTest.java` — 1
- `platform/system/service/src/test/java/com/cognora/platform/system/service/query/UserCrossDatabaseQueryServiceTest.java` — 2

## platform/tenant (3 files)

- `platform/tenant/service/src/main/java/com/cognora/platform/tenant/domain/entity/TenantSubscription.java` — 1
- `platform/tenant/service/src/main/java/com/cognora/platform/tenant/mapper/TenantSubscriptionMapper.java` — 1
- `platform/tenant/service/src/main/java/com/cognora/platform/tenant/service/ITenantSubscriptionService.java` — 1

## scm/finance (11 files)

- `scm/finance/api/src/main/java/com/cognora/scm/finance/api/FinanceDubboService.java` — 14
- `scm/finance/service/src/main/java/com/cognora/scm/finance/domain/entity/FreightRule.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/domain/entity/PlatformServiceFee.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/domain/entity/ReconciliationRecord.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/domain/entity/SettlementItem.java` — 2
- `scm/finance/service/src/main/java/com/cognora/scm/finance/mapper/FreightRuleMapper.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/mapper/PlatformServiceFeeMapper.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/mapper/ReconciliationRecordMapper.java` — 1
- `scm/finance/service/src/main/java/com/cognora/scm/finance/mapper/SettlementItemMapper.java` — 2
- `scm/finance/service/src/main/java/com/cognora/scm/finance/service/impl/FreightRuleServiceImpl.java` — 5
- `scm/finance/service/src/main/java/com/cognora/scm/finance/service/impl/SettlementOrderServiceImpl.java` — 4

## scm/order (10 files)

- `scm/order/api/src/main/java/com/cognora/scm/order/api/OrderDubboService.java` — 9
- `scm/order/service/src/main/java/com/cognora/scm/order/domain/entity/OrdOrderItem.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/domain/entity/OrdPayment.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/domain/entity/OrdStatusHistory.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/mapper/OrdOrderItemMapper.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/mapper/OrdPaymentMapper.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/mapper/OrdStatusHistoryMapper.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/service/IOrdOrderItemService.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/service/IOrdPaymentService.java` — 2
- `scm/order/service/src/main/java/com/cognora/scm/order/service/IOrdStatusHistoryService.java` — 2

## scm/purchase (9 files)

- `scm/purchase/api/src/main/java/com/cognora/scm/purchase/api/PurchaseDubboService.java` — 8
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurOrderItem.java` — 2
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurPlan.java` — 1
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurPlanItem.java` — 2
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurPriceComparisonItem.java` — 1
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurReceiptItem.java` — 1
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/domain/entity/PurRequestItem.java` — 1
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/mapper/PurOrderItemMapper.java` — 2
- `scm/purchase/service/src/main/java/com/cognora/scm/purchase/service/impl/PurContractServiceImpl.java` — 1
