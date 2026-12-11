package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.AbTest;
import com.cognora.ecom.promotion.domain.entity.AbTestAssignment;

public interface IAbTestService extends IService<AbTest> {

    Page<AbTest> pageQuery(int page, int size, Integer status, String keyword);

    AbTest createTest(AbTest test);

    AbTest updateStatus(Long id, Integer status);

    /**
     * 更新实验配置：名称、类型、变体、流量分配与时间窗；未提供的字段保持原值。
     */
    AbTest updateTest(Long id, AbTest patch);

    /**
     * 按 (testId, userId) 幂等分流：已有分配直接返回，否则按变体列表哈希取模分配。
     */
    AbTestAssignment assign(Long testId, String userId);

    AbTestAssignment getAssignment(Long testId, String userId);
}
