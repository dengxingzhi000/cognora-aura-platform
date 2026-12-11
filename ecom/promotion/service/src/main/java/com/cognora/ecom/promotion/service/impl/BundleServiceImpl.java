package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.Bundle;
import com.cognora.ecom.promotion.domain.entity.BundleItem;
import com.cognora.ecom.promotion.mapper.BundleItemMapper;
import com.cognora.ecom.promotion.mapper.BundleMapper;
import com.cognora.ecom.promotion.service.IBundleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class BundleServiceImpl extends ServiceImpl<BundleMapper, Bundle> implements IBundleService {

    private final BundleItemMapper bundleItemMapper;

    @Override
    public Page<Bundle> pageQuery(int page, int size, Integer status, String keyword) {
        LambdaQueryWrapper<Bundle> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(status != null, Bundle::getStatus, status)
                .like(StringUtils.hasText(keyword), Bundle::getBundleName, keyword)
                .orderByDesc(Bundle::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public List<BundleItem> listItems(Long bundleId) {
        return bundleItemMapper.selectList(new LambdaQueryWrapper<BundleItem>()
                .eq(BundleItem::getBundleId, bundleId)
                .orderByAsc(BundleItem::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bundle createBundle(Bundle bundle, List<BundleItem> items) {
        if (bundle.getCreatedAt() == null) {
            bundle.setCreatedAt(LocalDateTime.now());
        }
        if (bundle.getStatus() == null) {
            bundle.setStatus(1);
        }
        if (bundle.getMinQuantity() == null) {
            bundle.setMinQuantity(2);
        }
        save(bundle);
        writeItems(bundle.getId(), items);
        log.info("Bundle created: id={}, items={}", bundle.getId(), items == null ? 0 : items.size());
        return bundle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bundle updateBundle(Long id, Bundle patch) {
        Bundle bundle = getById(id);
        if (bundle == null) {
            throw new IllegalArgumentException("Bundle not found: " + id);
        }
        if (StringUtils.hasText(patch.getBundleName())) {
            bundle.setBundleName(patch.getBundleName());
        }
        if (patch.getBundleType() != null) {
            bundle.setBundleType(patch.getBundleType());
        }
        if (patch.getDiscountType() != null) {
            bundle.setDiscountType(patch.getDiscountType());
        }
        if (patch.getDiscountValue() != null) {
            bundle.setDiscountValue(patch.getDiscountValue());
        }
        if (patch.getMinQuantity() != null) {
            bundle.setMinQuantity(patch.getMinQuantity());
        }
        if (patch.getStatus() != null) {
            bundle.setStatus(patch.getStatus());
        }
        updateById(bundle);
        return bundle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<BundleItem> replaceItems(Long bundleId, List<BundleItem> items) {
        bundleItemMapper.delete(new LambdaQueryWrapper<BundleItem>().eq(BundleItem::getBundleId, bundleId));
        writeItems(bundleId, items);
        return listItems(bundleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeBundle(Long id) {
        removeById(id);
        bundleItemMapper.delete(new LambdaQueryWrapper<BundleItem>().eq(BundleItem::getBundleId, id));
    }

    private void writeItems(Long bundleId, List<BundleItem> items) {
        if (items == null) {
            return;
        }
        for (BundleItem item : items) {
            item.setId(null);
            item.setBundleId(bundleId);
            if (item.getQuantity() == null) {
                item.setQuantity(1);
            }
            if (item.getIsRequired() == null) {
                item.setIsRequired(Boolean.TRUE);
            }
            bundleItemMapper.insert(item);
        }
    }
}
