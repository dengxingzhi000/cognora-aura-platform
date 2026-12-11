package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.Bundle;
import com.cognora.ecom.promotion.domain.entity.BundleItem;

import java.util.List;

public interface IBundleService extends IService<Bundle> {

    Page<Bundle> pageQuery(int page, int size, Integer status, String keyword);

    List<BundleItem> listItems(Long bundleId);

    /**
     * 新建套餐及其明细（明细整体覆盖写入）。
     */
    Bundle createBundle(Bundle bundle, List<BundleItem> items);

    Bundle updateBundle(Long id, Bundle patch);

    List<BundleItem> replaceItems(Long bundleId, List<BundleItem> items);

    void removeBundle(Long id);
}
