package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.dto.CreateTipRequest;
import com.cognora.ecom.live.domain.dto.TipPaidRequest;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.domain.vo.LiveTipRankItem;

import java.util.List;

public interface ILiveTipService extends IService<LiveTip> {

    LiveTip createTip(Long roomId, CreateTipRequest request, String userId);

    LiveTip getByTipNo(String tipNo);

    Page<LiveTip> pageQuery(int page, int size, Long roomId, String userId, String status);

    boolean markPaid(String tipNo, TipPaidRequest request);

    List<LiveTipRankItem> rank(Long roomId, int limit);
}
