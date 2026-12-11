package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.AbTest;
import com.cognora.ecom.promotion.domain.entity.AbTestAssignment;
import com.cognora.ecom.promotion.mapper.AbTestAssignmentMapper;
import com.cognora.ecom.promotion.mapper.AbTestMapper;
import com.cognora.ecom.promotion.service.IAbTestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Slf4j
@Service
public class AbTestServiceImpl extends ServiceImpl<AbTestMapper, AbTest> implements IAbTestService {

    private static final String DEFAULT_VARIANT = "A";

    private final AbTestAssignmentMapper assignmentMapper;

    @Override
    public Page<AbTest> pageQuery(int page, int size, Integer status, String keyword) {
        LambdaQueryWrapper<AbTest> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(status != null, AbTest::getStatus, status)
                .like(StringUtils.hasText(keyword), AbTest::getTestName, keyword)
                .orderByDesc(AbTest::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbTest createTest(AbTest test) {
        if (test.getCreatedAt() == null) {
            test.setCreatedAt(LocalDateTime.now());
        }
        if (test.getStatus() == null) {
            test.setStatus(1);
        }
        save(test);
        log.info("A/B test created: id={}", test.getId());
        return test;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbTest updateStatus(Long id, Integer status) {
        AbTest test = getById(id);
        if (test == null) {
            throw new IllegalArgumentException("A/B test not found: " + id);
        }
        test.setStatus(status);
        updateById(test);
        return test;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbTest updateTest(Long id, AbTest patch) {
        AbTest test = getById(id);
        if (test == null) {
            throw new IllegalArgumentException("A/B test not found: " + id);
        }
        if (StringUtils.hasText(patch.getTestName())) {
            test.setTestName(patch.getTestName());
        }
        if (StringUtils.hasText(patch.getTestType())) {
            test.setTestType(patch.getTestType());
        }
        if (patch.getVariantsJson() != null) {
            test.setVariantsJson(patch.getVariantsJson());
        }
        if (patch.getTrafficSplit() != null) {
            test.setTrafficSplit(patch.getTrafficSplit());
        }
        if (patch.getStartTime() != null) {
            test.setStartTime(patch.getStartTime());
        }
        if (patch.getEndTime() != null) {
            test.setEndTime(patch.getEndTime());
        }
        if (patch.getStatus() != null) {
            test.setStatus(patch.getStatus());
        }
        updateById(test);
        log.info("A/B test updated: id={}", id);
        return test;
    }

    /**
     * 分流用 userId 的稳定哈希取模，保证同一用户在同一实验里始终命中同一变体；
     * 并发插入撞唯一约束时回读已有记录。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbTestAssignment assign(Long testId, String userId) {
        AbTestAssignment existing = getAssignment(testId, userId);
        if (existing != null) {
            return existing;
        }
        AbTest test = getById(testId);
        if (test == null) {
            throw new IllegalArgumentException("A/B test not found: " + testId);
        }
        List<String> variants = variantNames(test);
        String variant = variants.isEmpty()
                ? DEFAULT_VARIANT
                : variants.get(Math.floorMod(stableIndex(userId, variants.size()), variants.size()));
        AbTestAssignment assignment = new AbTestAssignment()
                .setTestId(testId)
                .setUserId(userId)
                .setVariant(variant)
                .setAssignedAt(LocalDateTime.now());
        try {
            assignmentMapper.insert(assignment);
        } catch (DuplicateKeyException ex) {
            AbTestAssignment raced = getAssignment(testId, userId);
            if (raced != null) {
                return raced;
            }
            throw ex;
        }
        return assignment;
    }

    @Override
    public AbTestAssignment getAssignment(Long testId, String userId) {
        List<AbTestAssignment> assignments = assignmentMapper.selectList(
                new LambdaQueryWrapper<AbTestAssignment>()
                        .eq(AbTestAssignment::getTestId, testId)
                        .eq(AbTestAssignment::getUserId, userId));
        return assignments.isEmpty() ? null : assignments.get(0);
    }

    /**
     * 变体取自 variants_json 的键（缺省 fallback 到 traffic_split 的键）。
     */
    private List<String> variantNames(AbTest test) {
        List<String> names = new ArrayList<>();
        Map<String, Object> variants = test.getVariantsJson();
        if (variants != null && !variants.isEmpty()) {
            names.addAll(variants.keySet());
            return names;
        }
        Map<String, Object> split = test.getTrafficSplit();
        if (split != null && !split.isEmpty()) {
            names.addAll(split.keySet());
        }
        return names;
    }

    private int stableIndex(String userId, int bound) {
        if (userId == null) {
            return 0;
        }
        int hash = BigInteger.valueOf(userId.hashCode()).abs().mod(BigInteger.valueOf(Math.max(1, bound))).intValue();
        return hash;
    }
}
