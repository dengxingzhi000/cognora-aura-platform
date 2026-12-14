package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.entity.LiveGift;

import java.util.List;

public interface ILiveGiftService extends IService<LiveGift> {

    Page<LiveGift> pageQuery(int page, int size, Boolean enabled, String keyword);

    List<LiveGift> listEnabled();

    LiveGift createGift(LiveGift gift);

    LiveGift updateGift(Long id, LiveGift patch);

    void removeGift(Long id);
}
