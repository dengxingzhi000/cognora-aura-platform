package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.FlashSale;
import com.cognora.ecom.promotion.mapper.FlashSaleMapper;
import com.cognora.ecom.promotion.service.IFlashSaleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class FlashSaleServiceImpl extends ServiceImpl<FlashSaleMapper, FlashSale> implements IFlashSaleService {

    private final RedisTemplate<String, Object> redisTemplate;

    private static final String FLASH_STOCK_KEY = "flash_sale:stock:";

    @Override
    public Page<FlashSale> pageQuery(int page, int size, Integer status, Long productId) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
        return page(new Page<>(page, size), new LambdaQueryWrapper<FlashSale>()
                .eq(status != null, FlashSale::getStatus, status)
                .eq(productId != null, FlashSale::getProductId, productId)
                .orderByDesc(FlashSale::getStartTime));
    }

    @Override
    public FlashSale getFlashSale(Long id) {
        FlashSale flashSale = getById(id);
        if (flashSale == null) {
            throw new IllegalArgumentException("Flash sale not found: " + id);
        }
        return flashSale;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FlashSale createFlashSale(FlashSale flashSale) {
        if (flashSale == null || flashSale.getProductId() == null || flashSale.getSkuId() == null) {
            throw new IllegalArgumentException("productId and skuId are required");
        }
        if (flashSale.getFlashPrice() == null || flashSale.getFlashPrice().signum() < 0) {
            throw new IllegalArgumentException("flashPrice must not be negative");
        }
        if (flashSale.getFlashStock() == null || flashSale.getFlashStock() <= 0) {
            throw new IllegalArgumentException("flashStock must be greater than zero");
        }
        requireValidWindow(flashSale);
        flashSale.setSoldCount(0);
        if (flashSale.getStatus() == null) {
            flashSale.setStatus(0);
        }
        save(flashSale);
        log.info("Flash sale created: id={}, productId={}, skuId={}",
                flashSale.getId(), flashSale.getProductId(), flashSale.getSkuId());
        return flashSale;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FlashSale updateFlashSale(Long id, FlashSale patch) {
        FlashSale flashSale = getFlashSale(id);
        if (patch.getActivityId() != null) {
            flashSale.setActivityId(patch.getActivityId());
        }
        if (patch.getOriginalPrice() != null) {
            requireNonNegative(patch.getOriginalPrice(), "originalPrice");
            flashSale.setOriginalPrice(patch.getOriginalPrice());
        }
        if (patch.getFlashPrice() != null) {
            requireNonNegative(patch.getFlashPrice(), "flashPrice");
            flashSale.setFlashPrice(patch.getFlashPrice());
        }
        if (patch.getFlashStock() != null) {
            int sold = flashSale.getSoldCount() == null ? 0 : flashSale.getSoldCount();
            if (patch.getFlashStock() < sold) {
                throw new IllegalArgumentException(
                        "flashStock cannot be less than soldCount: " + sold);
            }
            flashSale.setFlashStock(patch.getFlashStock());
        }
        if (patch.getStartTime() != null) {
            flashSale.setStartTime(patch.getStartTime());
        }
        if (patch.getEndTime() != null) {
            flashSale.setEndTime(patch.getEndTime());
        }
        validateWindow(flashSale);
        if (patch.getStatus() != null) {
            flashSale.setStatus(requireValidStatus(patch.getStatus()));
        }
        updateById(flashSale);
        return flashSale;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FlashSale updateStatus(Long id, Integer status) {
        FlashSale flashSale = getFlashSale(id);
        flashSale.setStatus(requireValidStatus(status));
        updateById(flashSale);
        log.info("Flash sale status changed: id={}, status={}", id, status);
        return flashSale;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeFlashSale(Long id) {
        getFlashSale(id);
        removeById(id);
    }

    @Override
    public List<FlashSale> getActiveFlashSales() {
        LocalDateTime now = LocalDateTime.now();
        return list(new LambdaQueryWrapper<FlashSale>()
                .eq(FlashSale::getStatus, 1)
                .le(FlashSale::getStartTime, now)
                .ge(FlashSale::getEndTime, now));
    }

    @Override
    public boolean checkStock(Long flashSaleId, Long skuId) {
        String key = FLASH_STOCK_KEY + flashSaleId + ":" + skuId;
        Object stock = redisTemplate.opsForValue().get(key);
        if (stock != null) {
            try {
                return Integer.parseInt(stock.toString()) > 0;
            } catch (NumberFormatException e) {
                log.warn("Malformed flash sale stock cached for key={}, falling back to database", key);
            }
        }

        FlashSale flashSale = getById(flashSaleId);
        if (flashSale == null || !flashSale.getSkuId().equals(skuId)) {
            return false;
        }

        int remaining = flashSale.getFlashStock() - flashSale.getSoldCount();
        redisTemplate.opsForValue().set(key, String.valueOf(remaining), Duration.ofSeconds(30));
        return remaining > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deductStock(Long flashSaleId, Long skuId, Integer quantity) {
        String key = FLASH_STOCK_KEY + flashSaleId + ":" + skuId;

        Long remaining = redisTemplate.opsForValue().decrement(key, quantity);
        if (remaining == null || remaining < 0) {
            if (remaining != null) {
                redisTemplate.opsForValue().increment(key, quantity);
            }
            return false;
        }

        FlashSale flashSale = getById(flashSaleId);
        if (flashSale == null) {
            return false;
        }

        flashSale.setSoldCount(flashSale.getSoldCount() + quantity);
        updateById(flashSale);

        log.info("Flash sale stock deducted: flashSaleId={}, skuId={}, quantity={}", flashSaleId, skuId, quantity);
        return true;
    }

    @Override
    public FlashSale getByProductAndSku(Long productId, Long skuId) {
        LocalDateTime now = LocalDateTime.now();
        return getOne(new LambdaQueryWrapper<FlashSale>()
                .eq(FlashSale::getProductId, productId)
                .eq(FlashSale::getSkuId, skuId)
                .eq(FlashSale::getStatus, 1)
                .le(FlashSale::getStartTime, now)
                .ge(FlashSale::getEndTime, now));
    }

    private void requireValidWindow(FlashSale flashSale) {
        if (flashSale.getStartTime() == null || flashSale.getEndTime() == null) {
            throw new IllegalArgumentException("startTime and endTime are required");
        }
        validateWindow(flashSale);
    }

    private void validateWindow(FlashSale flashSale) {
        if (flashSale.getStartTime() != null && flashSale.getEndTime() != null
                && !flashSale.getStartTime().isBefore(flashSale.getEndTime())) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }
    }

    private void requireNonNegative(java.math.BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
    }

    private int requireValidStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("status must be 0 or 1");
        }
        return status;
    }
}
