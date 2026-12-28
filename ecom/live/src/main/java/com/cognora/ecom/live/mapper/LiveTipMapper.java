package com.cognora.ecom.live.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.domain.vo.LiveTipRankItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface LiveTipMapper extends BaseMapper<LiveTip> {

    @Select("SELECT user_id, SUM(amount) AS total_amount, SUM(quantity) AS quantity, COUNT(*) AS tip_count "
            + "FROM live_tip WHERE room_id = #{roomId} AND status = 'PAID' "
            + "GROUP BY user_id ORDER BY total_amount DESC LIMIT #{limit}")
    List<LiveTipRankItem> selectRank(@Param("roomId") Long roomId, @Param("limit") int limit);
}
