package com.cognora.ecom.live.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 打赏榜单项：同一用户在一场直播内的打赏汇总。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LiveTipRankItem {

    private String userId;

    private BigDecimal totalAmount;

    private Integer quantity;

    private Integer tipCount;
}
