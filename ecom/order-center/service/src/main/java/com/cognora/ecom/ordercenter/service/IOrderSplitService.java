package com.cognora.ecom.ordercenter.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderSplit;

import java.util.List;

public interface IOrderSplitService extends IService<OcOrderSplit> {

    List<OcOrderSplit> listByParent(String parentOrderNo);

    Page<OcOrderSplit> pageQuery(int page, int size, String parentOrderNo, String splitType);

    /**
     * 记录一条拆单关系：同一父单下的子单号唯一。
     */
    OcOrderSplit createSplit(String parentOrderNo, String childOrderNo, String splitType, String splitReason);

    List<OcOrderSplit> listByChild(String childOrderNo);
}
