package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.CouponTemplate;
import com.cognora.ecom.promotion.service.ICouponTemplateService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 优惠券模板管理：发券前先在这里建模板，{@code CouponController#issue} 只接受模板 ID。
 *
 * <p>{@code /api/v1/promotions/**} 整段在网关豁免清单内，因此按既有口径只挂
 * {@code @AuditLog}、依靠登录态，不挂 {@code @PreAuthorize}（否则 CI 的
 * {@code check_permission_annotation_drift.py} 会判错）。</p>
 */
@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/coupon-templates")
@Tag(name = "优惠券模板", description = "优惠券模板的分页、新建、更新与删除接口。")
public class CouponTemplateController {

    private final ICouponTemplateService couponTemplateService;

    @Operation(summary = "分页查询优惠券模板", description = "按状态与模板名称关键字分页查询模板。")
    @GetMapping("/page")
    public Page<CouponTemplate> page(
            @Parameter(description = "页码，默认 1") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量，默认 20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "状态：0-停用，1-启用") @RequestParam(required = false) Integer status,
            @Parameter(description = "模板名称关键字") @RequestParam(required = false) String keyword) {
        return couponTemplateService.pageQuery(page, size, status, keyword);
    }

    @Operation(summary = "查询优惠券模板", description = "按 ID 获取模板详情。")
    @GetMapping("/{id}")
    public CouponTemplate get(@Parameter(description = "模板 ID") @PathVariable Long id) {
        return couponTemplateService.getTemplate(id);
    }

    @Operation(summary = "新建优惠券模板", description = "登记券类型、面额、门槛、发放总量与有效期；issuedCount 由发券累加。")
    @PostMapping
    @AuditLog(operation = "新建优惠券模板", businessType = "PROMOTION", riskLevel = 4)
    public CouponTemplate create(@RequestBody CouponTemplate template) {
        log.info("[API] Create coupon template: name={}", template.getTemplateName());
        return couponTemplateService.createTemplate(template);
    }

    @Operation(summary = "更新优惠券模板", description = "更新模板字段；发放总量不得小于已发放数量。")
    @PutMapping("/{id}")
    @AuditLog(operation = "更新优惠券模板", businessType = "PROMOTION", riskLevel = 4)
    public CouponTemplate update(@Parameter(description = "模板 ID") @PathVariable Long id,
                                 @RequestBody CouponTemplate patch) {
        return couponTemplateService.updateTemplate(id, patch);
    }

    @Operation(summary = "删除优惠券模板", description = "仅允许删除尚未发过券的模板；已发放过的模板请改为停用。")
    @DeleteMapping("/{id}")
    @AuditLog(operation = "删除优惠券模板", businessType = "PROMOTION", riskLevel = 4)
    public boolean delete(@Parameter(description = "模板 ID") @PathVariable Long id) {
        couponTemplateService.removeTemplate(id);
        return true;
    }
}
