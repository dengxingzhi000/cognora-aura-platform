package com.cognora.ecom.fulfillment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlConfig;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlOrder;

public interface IThreePlService extends IService<ThreePlConfig> {

    Page<ThreePlConfig> pageConfigs(int page, int size, String providerName, Integer status);

    ThreePlConfig createConfig(ThreePlConfig config);

    ThreePlConfig updateConfig(Long id, ThreePlConfig patch);

    void removeConfig(Long id);

    Page<ThreePlOrder> pageOrders(int page, int size, String fulfillmentNo, Integer status);

    /**
     * 为履约单登记 3PL 委托单：同一 (fulfillmentNo, providerId) 已存在时直接返回。
     */
    ThreePlOrder createOrder(ThreePlOrder order);

    /**
     * 更新 3PL 委托单：服务商单号、服务类型、费用与状态；未提供的字段保持原值。
     */
    ThreePlOrder updateOrder(Long id, ThreePlOrder patch);

    void removeOrder(Long id);
}
