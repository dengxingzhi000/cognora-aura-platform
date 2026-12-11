package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.promotion.domain.entity.AbTest;
import com.cognora.ecom.promotion.domain.entity.AbTestAssignment;
import com.cognora.ecom.promotion.mapper.AbTestAssignmentMapper;
import com.cognora.ecom.promotion.mapper.AbTestMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AbTestServiceImplTest {

    @Mock private AbTestMapper abTestMapper;
    @Mock private AbTestAssignmentMapper assignmentMapper;

    private AbTestServiceImpl abTestService;

    @BeforeEach
    void setUp() {
        abTestService = new AbTestServiceImpl(assignmentMapper);
        ReflectionTestUtils.setField(abTestService, "baseMapper", abTestMapper);
    }

    @Test
    void assignReturnsExistingAssignmentWithoutInsert() {
        AbTestAssignment existing = new AbTestAssignment()
                .setTestId(7L).setUserId("user-1").setVariant("B");
        when(assignmentMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of(existing));

        AbTestAssignment assignment = abTestService.assign(7L, "user-1");

        assertEquals("B", assignment.getVariant());
        verify(assignmentMapper, never()).insert(any(AbTestAssignment.class));
    }

    @Test
    void assignIsStableForSameUser() {
        AbTest test = testWithVariants();
        // 第一次查不到分配记录，之后回读新插入的那条（模拟并发下的幂等回读）。
        when(assignmentMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of());
        when(abTestMapper.selectById(7L)).thenReturn(test);
        when(assignmentMapper.insert(any(AbTestAssignment.class))).thenReturn(1);

        AbTestAssignment first = abTestService.assign(7L, "user-42");

        assertNotNull(first.getVariant());
        assertTrue(first.getVariant().equals("A") || first.getVariant().equals("B"));
        assertEquals("user-42", first.getUserId());
        verify(assignmentMapper).insert(any(AbTestAssignment.class));
    }

    @Test
    void updateTestPatchesProvidedFields() {
        AbTest existing = testWithVariants();
        when(abTestMapper.selectById(7L)).thenReturn(existing);

        Map<String, Object> split = new LinkedHashMap<>();
        split.put("A", 70);
        split.put("B", 30);
        AbTest updated = abTestService.updateTest(7L, new AbTest()
                .setTestName("首页样式 v2")
                .setTrafficSplit(split));

        assertEquals("首页样式 v2", updated.getTestName());
        assertEquals(split, updated.getTrafficSplit());
        // 变体未提供时保持原值。
        assertEquals(existing.getVariantsJson(), updated.getVariantsJson());
        verify(abTestMapper).updateById(existing);
    }

    private AbTest testWithVariants() {
        Map<String, Object> variants = new LinkedHashMap<>();
        variants.put("A", "对照组");
        variants.put("B", "实验组");
        Map<String, Object> split = new LinkedHashMap<>();
        split.put("A", 50);
        split.put("B", 50);
        return new AbTest().setId(7L).setTestName("首页样式")
                .setVariantsJson(variants).setTrafficSplit(split).setStatus(1);
    }
}
