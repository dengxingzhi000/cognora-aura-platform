package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.CouponTemplate;

public interface ICouponTemplateService extends IService<CouponTemplate> {

    Page<CouponTemplate> pageQuery(int page, int size, Integer status, String keyword);

    CouponTemplate getTemplate(Long id);

    CouponTemplate createTemplate(CouponTemplate template);

    CouponTemplate updateTemplate(Long id, CouponTemplate patch);

    void removeTemplate(Long id);
}
