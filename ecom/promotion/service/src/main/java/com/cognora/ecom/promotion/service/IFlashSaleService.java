package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.FlashSale;

import java.util.List;

public interface IFlashSaleService extends IService<FlashSale> {

    Page<FlashSale> pageQuery(int page, int size, Integer status, Long productId);

    FlashSale getFlashSale(Long id);

    FlashSale createFlashSale(FlashSale flashSale);

    FlashSale updateFlashSale(Long id, FlashSale patch);

    FlashSale updateStatus(Long id, Integer status);

    void removeFlashSale(Long id);

    List<FlashSale> getActiveFlashSales();

    boolean checkStock(Long flashSaleId, Long skuId);

    boolean deductStock(Long flashSaleId, Long skuId, Integer quantity);

    FlashSale getByProductAndSku(Long productId, Long skuId);
}
