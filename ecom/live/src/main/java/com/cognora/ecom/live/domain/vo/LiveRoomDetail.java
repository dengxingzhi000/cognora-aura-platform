package com.cognora.ecom.live.domain.vo;

import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 直播间聚合视图：房间信息 + 小黄车商品 + 当前讲解位。
 */
@Data
@Accessors(chain = true)
public class LiveRoomDetail {

    private LiveRoom room;

    private List<LiveProduct> products;

    private Long pinnedProductId;
}
