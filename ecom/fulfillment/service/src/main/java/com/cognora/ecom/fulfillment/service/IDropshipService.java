package com.cognora.ecom.fulfillment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.fulfillment.domain.entity.DropshipConfig;
import com.cognora.ecom.fulfillment.domain.entity.DropshipOrder;

public interface IDropshipService extends IService<DropshipConfig> {

    Page<DropshipConfig> pageConfigs(int page, int size, Long supplierId, Long productId, Integer status);

    DropshipConfig createConfig(DropshipConfig config);

    DropshipConfig updateConfig(Long id, DropshipConfig patch);

    void removeConfig(Long id);

    Page<DropshipOrder> pageOrders(int page, int size, String fulfillmentNo, Integer status);

    DropshipOrder createOrder(DropshipOrder order);

    /**
     * 更新代销委托单：供应商单号与状态；未提供的字段保持原值。
     */
    DropshipOrder updateOrder(Long id, DropshipOrder patch);

    void removeOrder(Long id);
}
