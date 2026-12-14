package com.cognora.ecom.mall.service.impl;

import com.cognora.ecom.mall.mapper.BrowsingHistoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class BrowsingHistoryServiceImplTest {

    @Mock
    private BrowsingHistoryMapper browsingHistoryMapper;

    private BrowsingHistoryServiceImpl historyService;

    @BeforeEach
    void setUp() {
        historyService = new BrowsingHistoryServiceImpl();
        ReflectionTestUtils.setField(historyService, "baseMapper", browsingHistoryMapper);
    }

    @Test
    void adminPageQueryRejectsInvalidPage() {
        assertThrows(IllegalArgumentException.class,
                () -> historyService.pageQuery(null, 0, 20));
    }

    @Test
    void adminPageQueryRejectsOversizedPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> historyService.pageQuery(null, 1, 101));
    }
}
