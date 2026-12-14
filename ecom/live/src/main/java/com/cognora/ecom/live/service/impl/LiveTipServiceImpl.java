package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.CreateTipRequest;
import com.cognora.ecom.live.domain.dto.TipPaidRequest;
import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.domain.vo.LiveTipRankItem;
import com.cognora.ecom.live.mapper.LiveGiftMapper;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.mapper.LiveTipMapper;
import com.cognora.ecom.live.service.ILiveTipService;
import com.cognora.ecom.payment.api.PaymentDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveTipServiceImpl extends ServiceImpl<LiveTipMapper, LiveTip> implements ILiveTipService {

    /**
     * 打赏支付单号前缀。ecom-payment 在支付成功回调里按此前缀把通知路由到直播服务，
     * 两边的字面量必须保持一致（见 PaymentPaidListener）。
     */
    public static final String LIVE_TIP_ORDER_PREFIX = "LIVETIP-";

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUANTITY = 99;
    private static final int MAX_RANK_SIZE = 50;

    private final LiveRoomMapper roomMapper;
    private final LiveGiftMapper giftMapper;
    private final LiveMessageMapper messageMapper;

    @DubboReference(check = false)
    private PaymentDubboService paymentDubboService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveTip createTip(Long roomId, CreateTipRequest request, String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("userId is required");
        }
        if (request == null || request.getGiftId() == null) {
            throw new IllegalArgumentException("giftId is required");
        }
        LiveRoom room = requireRoom(roomId);
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new IllegalStateException("Room is not live: " + room.getStatus());
        }
        LiveGift gift = giftMapper.selectById(request.getGiftId());
        if (gift == null || !Boolean.TRUE.equals(gift.getEnabled())) {
            throw new IllegalArgumentException("Gift is not available: " + request.getGiftId());
        }
        int quantity = request.getQuantity() == null ? 1 : request.getQuantity();
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity must be between 1 and " + MAX_QUANTITY);
        }
        String channel = request.getPaymentChannel();
        if (!StringUtils.hasText(channel)) {
            throw new IllegalArgumentException("paymentChannel is required");
        }
        if (request.getMessage() != null && request.getMessage().length() > 255) {
            throw new IllegalArgumentException("message must not exceed 255 characters");
        }
        String idempotencyKey = request.getIdempotencyKey();
        if (idempotencyKey != null && idempotencyKey.length() > 64) {
            throw new IllegalArgumentException("idempotencyKey must not exceed 64 characters");
        }

        if (StringUtils.hasText(idempotencyKey)) {
            LiveTip existing = getOne(new LambdaQueryWrapper<LiveTip>()
                    .eq(LiveTip::getIdempotencyKey, idempotencyKey)
                    .last("LIMIT 1"));
            if (existing != null) {
                if (!userId.equals(existing.getUserId())) {
                    throw new org.springframework.security.access.AccessDeniedException(
                            "Access denied: idempotency key belongs to another user");
                }
                return ensurePaymentOrder(existing, channel);
            }
        }

        BigDecimal amount = gift.getPrice().multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);

        LiveTip tip = new LiveTip()
                .setTipNo(nextTipNo())
                .setRoomId(roomId)
                .setGiftId(gift.getId())
                .setGiftName(gift.getName())
                .setUserId(userId)
                .setQuantity(quantity)
                .setAmount(amount)
                .setStatus(LiveStatuses.TIP_PENDING)
                .setPaymentChannel(channel)
                .setIdempotencyKey(StringUtils.hasText(idempotencyKey) ? idempotencyKey : null)
                .setMessage(request.getMessage())
                .setCreatedAt(LocalDateTime.now());
        save(tip);
        log.info("Live tip created: tipNo={}, roomId={}, userId={}, amount={}",
                tip.getTipNo(), roomId, userId, amount);
        return ensurePaymentOrder(tip, channel);
    }

    @Override
    public LiveTip getByTipNo(String tipNo) {
        if (!StringUtils.hasText(tipNo)) {
            throw new IllegalArgumentException("tipNo is required");
        }
        return getOne(new LambdaQueryWrapper<LiveTip>()
                .eq(LiveTip::getTipNo, tipNo)
                .last("LIMIT 1"));
    }

    @Override
    public Page<LiveTip> pageQuery(int page, int size, Long roomId, String userId, String status) {
        validatePage(page, size);
        LambdaQueryWrapper<LiveTip> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(roomId != null, LiveTip::getRoomId, roomId)
                .eq(StringUtils.hasText(userId), LiveTip::getUserId, userId)
                .eq(StringUtils.hasText(status), LiveTip::getStatus, status)
                .orderByDesc(LiveTip::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean markPaid(String tipNo, TipPaidRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("paid request is required");
        }
        if (!StringUtils.hasText(request.getTransactionId())) {
            throw new IllegalArgumentException("transactionId is required");
        }
        if (request.getPaidAmount() == null) {
            throw new IllegalArgumentException("paidAmount is required");
        }
        LiveTip tip = getByTipNo(tipNo);
        if (tip == null) {
            throw new IllegalArgumentException("Tip not found: " + tipNo);
        }
        if (LiveStatuses.TIP_PAID.equals(tip.getStatus())) {
            log.info("Ignoring duplicate live tip paid callback: tipNo={}", tipNo);
            return true;
        }
        if (!LiveStatuses.TIP_PENDING.equals(tip.getStatus())) {
            throw new IllegalStateException("Tip is not payable, status: " + tip.getStatus());
        }
        if (StringUtils.hasText(tip.getPaymentNo())
                && StringUtils.hasText(request.getPaymentNo())
                && !tip.getPaymentNo().equals(request.getPaymentNo())) {
            throw new IllegalStateException("paymentNo does not match the tip payment");
        }
        if (request.getPaidAmount().compareTo(tip.getAmount()) != 0) {
            throw new IllegalStateException("paidAmount does not match the tip amount");
        }

        tip.setStatus(LiveStatuses.TIP_PAID);
        tip.setPaymentNo(StringUtils.hasText(request.getPaymentNo())
                ? request.getPaymentNo() : tip.getPaymentNo());
        tip.setTransactionId(request.getTransactionId());
        tip.setPaidAt(LocalDateTime.now());
        updateById(tip);

        roomMapper.update(null, new LambdaUpdateWrapper<LiveRoom>()
                .eq(LiveRoom::getId, tip.getRoomId())
                .setSql("tip_total_amount = COALESCE(tip_total_amount, 0) + "
                        + tip.getAmount().toPlainString())
                .setSql("tip_count = COALESCE(tip_count, 0) + 1"));

        LiveMessage message = new LiveMessage()
                .setRoomId(tip.getRoomId())
                .setUserId(tip.getUserId())
                .setNickname("系统")
                .setContent("打赏了 " + tip.getGiftName() + " × " + tip.getQuantity())
                .setType(LiveStatuses.MESSAGE_GIFT)
                .setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);

        log.info("Live tip paid: tipNo={}, paymentNo={}, amount={}",
                tipNo, tip.getPaymentNo(), tip.getAmount());
        return true;
    }

    @Override
    public List<LiveTipRankItem> rank(Long roomId, int limit) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        int max = Math.max(1, Math.min(limit, MAX_RANK_SIZE));
        List<LiveTip> tips = list(new LambdaQueryWrapper<LiveTip>()
                .eq(LiveTip::getRoomId, roomId)
                .eq(LiveTip::getStatus, LiveStatuses.TIP_PAID));
        Map<String, LiveTipRankItem> aggregated = new LinkedHashMap<>();
        for (LiveTip tip : tips) {
            LiveTipRankItem item = aggregated.get(tip.getUserId());
            if (item == null) {
                aggregated.put(tip.getUserId(), new LiveTipRankItem(
                        tip.getUserId(), tip.getAmount(), tip.getQuantity(), 1));
            } else {
                item.setTotalAmount(item.getTotalAmount().add(tip.getAmount()));
                item.setQuantity(item.getQuantity() + tip.getQuantity());
                item.setTipCount(item.getTipCount() + 1);
            }
        }
        List<LiveTipRankItem> ranked = new ArrayList<>(aggregated.values());
        ranked.sort(Comparator.comparing(LiveTipRankItem::getTotalAmount).reversed());
        return ranked.size() > max ? ranked.subList(0, max) : ranked;
    }

    /**
     * 创建（或复用）支付单。Dubbo 调用失败会让整个事务回滚，避免留下没有支付单的打赏。
     */
    private LiveTip ensurePaymentOrder(LiveTip tip, String channel) {
        if (StringUtils.hasText(tip.getPaymentNo())) {
            return tip;
        }
        String paymentNo = paymentDubboService.createPayment(
                tip.getTipNo(), tip.getUserId(), tip.getAmount(), channel);
        if (!StringUtils.hasText(paymentNo)) {
            throw new IllegalStateException("Payment service returned no payment number");
        }
        tip.setPaymentNo(paymentNo);
        tip.setPaymentChannel(channel);
        updateById(tip);
        return tip;
    }

    private LiveRoom requireRoom(Long roomId) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        return room;
    }

    private void validatePage(int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than or equal to 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private static String nextTipNo() {
        return LIVE_TIP_ORDER_PREFIX + System.currentTimeMillis()
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
