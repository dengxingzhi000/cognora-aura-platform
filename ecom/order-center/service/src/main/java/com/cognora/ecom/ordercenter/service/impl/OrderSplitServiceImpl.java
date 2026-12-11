package com.cognora.ecom.ordercenter.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderSplit;
import com.cognora.ecom.ordercenter.mapper.OcOrderSplitMapper;
import com.cognora.ecom.ordercenter.service.IOrderSplitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class OrderSplitServiceImpl extends ServiceImpl<OcOrderSplitMapper, OcOrderSplit>
        implements IOrderSplitService {

    @Override
    public List<OcOrderSplit> listByParent(String parentOrderNo) {
        return list(new LambdaQueryWrapper<OcOrderSplit>()
                .eq(OcOrderSplit::getParentOrderNo, parentOrderNo)
                .orderByAsc(OcOrderSplit::getCreatedAt));
    }

    @Override
    public Page<OcOrderSplit> pageQuery(int page, int size, String parentOrderNo, String splitType) {
        LambdaQueryWrapper<OcOrderSplit> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(parentOrderNo), OcOrderSplit::getParentOrderNo, parentOrderNo)
                .eq(StringUtils.hasText(splitType), OcOrderSplit::getSplitType, splitType)
                .orderByDesc(OcOrderSplit::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OcOrderSplit createSplit(String parentOrderNo, String childOrderNo,
                                    String splitType, String splitReason) {
        if (!StringUtils.hasText(parentOrderNo) || !StringUtils.hasText(childOrderNo)) {
            throw new IllegalArgumentException("parentOrderNo and childOrderNo are required");
        }
        if (parentOrderNo.equals(childOrderNo)) {
            throw new IllegalArgumentException("childOrderNo must differ from parentOrderNo");
        }
        OcOrderSplit existing = getOne(new LambdaQueryWrapper<OcOrderSplit>()
                .eq(OcOrderSplit::getParentOrderNo, parentOrderNo)
                .eq(OcOrderSplit::getChildOrderNo, childOrderNo)
                .last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        OcOrderSplit split = new OcOrderSplit()
                .setParentOrderNo(parentOrderNo)
                .setChildOrderNo(childOrderNo)
                .setSplitType(splitType)
                .setSplitReason(splitReason)
                .setCreatedAt(LocalDateTime.now());
        try {
            save(split);
        } catch (DuplicateKeyException ex) {
            OcOrderSplit raced = getOne(new LambdaQueryWrapper<OcOrderSplit>()
                    .eq(OcOrderSplit::getParentOrderNo, parentOrderNo)
                    .eq(OcOrderSplit::getChildOrderNo, childOrderNo)
                    .last("LIMIT 1"));
            if (raced != null) {
                return raced;
            }
            throw ex;
        }
        log.info("Order split recorded: parent={}, child={}", parentOrderNo, childOrderNo);
        return split;
    }

    @Override
    public List<OcOrderSplit> listByChild(String childOrderNo) {
        return list(new LambdaQueryWrapper<OcOrderSplit>()
                .eq(OcOrderSplit::getChildOrderNo, childOrderNo));
    }
}
