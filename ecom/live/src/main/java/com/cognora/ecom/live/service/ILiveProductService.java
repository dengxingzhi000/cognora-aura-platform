package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.entity.LiveProduct;

public interface ILiveProductService extends IService<LiveProduct> {

    Page<LiveProduct> pageQuery(int page, int size, Long roomId, String status);

    LiveProduct addProduct(Long roomId, LiveProduct link);

    LiveProduct updateProduct(Long id, LiveProduct patch);

    LiveProduct pin(Long id, boolean pinned);

    LiveProduct click(Long id);

    void removeProduct(Long id);
}
