package com.cognora.ecom.payment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.payment.domain.entity.ChannelConfig;

public interface IChannelConfigService extends IService<ChannelConfig> {

    Page<ChannelConfig> pageQuery(int page, int size, String channelName, Integer status);

    ChannelConfig createChannel(ChannelConfig config);

    ChannelConfig updateChannel(Long id, ChannelConfig patch);

    void removeChannel(Long id);

    /**
     * 取启用中的渠道配置；供后续接入渠道网关使用。
     */
    ChannelConfig findEnabled(String channelName);
}
