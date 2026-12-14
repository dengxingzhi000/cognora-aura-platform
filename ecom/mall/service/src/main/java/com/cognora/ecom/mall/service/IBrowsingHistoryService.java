package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.BrowsingHistory;

public interface IBrowsingHistoryService extends IService<BrowsingHistory> {

    BrowsingHistory record(String userId, Long productId, Long categoryId);

    Page<BrowsingHistory> pageByUser(String userId, int page, int size);

    /**
     * 管理端分页：{@code userId} 可为空（查全部用户），仅用于后台核对。
     */
    Page<BrowsingHistory> pageQuery(String userId, int page, int size);

    void clearByUser(String userId);
}
