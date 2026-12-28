package com.cognora.platform.common.domain;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PageResult 单元测试。
 */
class PageResultTest {

    @Test
    void ofCopiesPageMetadataAndRecords() {
        Page<String> page = new Page<>(2, 20, 45);
        page.setRecords(List.of("a", "b"));

        PageResult<String> result = PageResult.of(page);

        assertEquals(45L, result.getTotal());
        assertEquals(2L, result.getPageNum());
        assertEquals(20L, result.getPageSize());
        assertEquals(3L, result.getPages());
        assertEquals(List.of("a", "b"), result.getRecords());
    }

    @Test
    void ofRejectsNullPage() {
        assertThrows(NullPointerException.class, () -> PageResult.of(null));
    }
}
