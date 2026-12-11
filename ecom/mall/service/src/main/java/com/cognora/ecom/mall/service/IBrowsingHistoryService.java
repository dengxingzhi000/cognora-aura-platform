package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.BrowsingHistory;

public interface IBrowsingHistoryService extends IService<BrowsingHistory> {

    BrowsingHistory record(String userId, Long productId, Long categoryId);

    Page<BrowsingHistory> pageByUser(String userId, int page, int size);

    void clearByUser(String userId);
}
