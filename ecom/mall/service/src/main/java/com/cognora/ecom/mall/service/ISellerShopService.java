package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.SellerShop;

import java.util.List;

public interface ISellerShopService extends IService<SellerShop> {

    Page<SellerShop> pageQuery(int page, int size, Long sellerId, Integer status, String keyword);

    List<SellerShop> listBySeller(Long sellerId);

    SellerShop createShop(SellerShop shop);

    SellerShop updateShop(Long id, SellerShop patch);

    void removeShop(Long id);
}
