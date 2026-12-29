package com.cognora.ecom.live;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.live.controller.LiveGiftController;
import com.cognora.ecom.live.controller.LiveReviewController;
import com.cognora.ecom.live.controller.LiveRoomController;
import com.cognora.ecom.live.controller.LiveTipController;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.TipPaidRequest;
import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.mapper.LiveGiftMapper;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.mapper.LiveTipMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.service.ILiveGiftService;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.ecom.live.service.ILiveReviewService;
import com.cognora.ecom.live.service.ILiveRoomService;
import com.cognora.ecom.live.service.ILiveTicketService;
import com.cognora.ecom.live.service.ILiveTipService;
import com.cognora.ecom.live.service.impl.LiveGiftServiceImpl;
import com.cognora.ecom.live.service.impl.LiveRoomServiceImpl;
import com.cognora.ecom.live.service.impl.LiveTipServiceImpl;
import com.cognora.platform.common.tenant.TenantContextHolder;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LiveLogSanitizationTest {
    private static final String PAYLOAD = "value\r\n[INFO] forged log line";
    private static final String SANITIZED = "value__[INFO] forged log line";

    @Test
    void giftControllerSanitizesGiftName() {
        LiveGiftController controller = new LiveGiftController(mock(ILiveGiftService.class));

        assertLogSanitized(LiveGiftController.class,
                () -> controller.create(new LiveGift().setName(PAYLOAD)),
                "name=" + SANITIZED);
    }

    @Test
    void roomControllerSanitizesTitle() {
        LiveRoomController controller = new LiveRoomController(
                mock(ILiveRoomService.class), mock(ILiveTicketService.class));

        assertLogSanitized(LiveRoomController.class,
                () -> controller.create(new LiveRoom().setTitle(PAYLOAD)),
                "title=" + SANITIZED);
    }

    @Test
    void reviewControllerSanitizesStatus() {
        LiveReviewController controller = new LiveReviewController(mock(ILiveReviewService.class));

        assertLogSanitized(LiveReviewController.class,
                () -> controller.moderate(1L, PAYLOAD, null),
                "status=" + SANITIZED);
    }

    @Test
    void tipControllerSanitizesTipAndPaymentNumbers() {
        LiveTipController controller = new LiveTipController(mock(ILiveTipService.class));
        TipPaidRequest request = new TipPaidRequest();
        request.setPaymentNo(PAYLOAD);

        assertLogSanitized(LiveTipController.class,
                () -> controller.paid(PAYLOAD, request),
                "tipNo=" + SANITIZED, "paymentNo=" + SANITIZED);
    }

    @Test
    void giftServiceSanitizesGiftName() {
        LiveGiftMapper mapper = mock(LiveGiftMapper.class);
        when(mapper.insert(any(LiveGift.class))).thenReturn(1);
        LiveGiftServiceImpl service = new LiveGiftServiceImpl();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertLogSanitized(LiveGiftServiceImpl.class,
                () -> service.createGift(new LiveGift().setName(PAYLOAD).setPrice(BigDecimal.ONE)),
                "name=" + SANITIZED);
    }

    @Test
    void roomServiceSanitizesRoomAndAnchorNumbers() {
        LiveRoomMapper mapper = mock(LiveRoomMapper.class);
        when(mapper.insert(any(LiveRoom.class))).thenReturn(1);
        LiveRoomServiceImpl service = new LiveRoomServiceImpl(mock(LiveProductMapper.class),
                mock(ILiveLikeService.class), mock(ILivePresenceService.class), mock(LiveEventBroadcaster.class));
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertLogSanitized(LiveRoomServiceImpl.class,
                () -> service.createRoom(new LiveRoom().setTitle("title")
                        .setRoomNo(PAYLOAD).setAnchorId(PAYLOAD)),
                "roomNo=" + SANITIZED, "anchorId=" + SANITIZED);
    }

    @Test
    void tipServiceSanitizesTipNumberOnDuplicateCallback() {
        LiveTipMapper tipMapper = mock(LiveTipMapper.class);
        when(tipMapper.selectOne(any(Wrapper.class), eq(true)))
                .thenReturn(new LiveTip().setTipNo("LIVETIP-1").setStatus(LiveStatuses.TIP_PAID));
        LiveTipServiceImpl service = new LiveTipServiceImpl(mock(LiveRoomMapper.class), mock(LiveGiftMapper.class),
                mock(LiveMessageMapper.class), mock(LiveEventBroadcaster.class));
        ReflectionTestUtils.setField(service, "baseMapper", tipMapper);
        TipPaidRequest request = paidRequest();

        assertLogSanitized(LiveTipServiceImpl.class,
                () -> service.markPaid(PAYLOAD, request),
                "tipNo=" + SANITIZED);
    }

    @Test
    void tipServiceSanitizesTipAndPaymentNumbersOnPaidCallback() {
        UUID tenant = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
        TenantContextHolder.setTenantId(tenant);
        try {
            LiveTipMapper tipMapper = mock(LiveTipMapper.class);
            LiveRoomMapper roomMapper = mock(LiveRoomMapper.class);
            LiveMessageMapper messageMapper = mock(LiveMessageMapper.class);
            when(tipMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(new LiveTip()
                    .setTipNo("LIVETIP-1").setRoomId(1L).setGiftName("gift").setUserId("user-1")
                    .setQuantity(1).setAmount(new BigDecimal("66.00"))
                    .setStatus(LiveStatuses.TIP_PENDING));
            when(tipMapper.updateById(any(LiveTip.class))).thenReturn(1);
            when(roomMapper.update(any(), any())).thenReturn(1);
            when(messageMapper.insert(any(LiveMessage.class))).thenReturn(1);
            LiveTipServiceImpl service = new LiveTipServiceImpl(roomMapper, mock(LiveGiftMapper.class),
                    messageMapper, mock(LiveEventBroadcaster.class));
            ReflectionTestUtils.setField(service, "baseMapper", tipMapper);
            TipPaidRequest request = paidRequest();

            assertLogSanitized(LiveTipServiceImpl.class,
                    () -> service.markPaid(PAYLOAD, request),
                    "tipNo=" + SANITIZED, "paymentNo=" + SANITIZED);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private static TipPaidRequest paidRequest() {
        TipPaidRequest request = new TipPaidRequest();
        request.setPaymentNo(PAYLOAD);
        request.setPaidAmount(new BigDecimal("66.00"));
        request.setTransactionId("TXN-1");
        return request;
    }

    private static void assertLogSanitized(Class<?> source, Runnable action, String... expectedFragments) {
        Logger logger = (Logger) LoggerFactory.getLogger(source);
        Level originalLevel = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
            String messages = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (left, right) -> left + "\n" + right);
            for (String fragment : expectedFragments) {
                assertTrue(messages.contains(fragment),
                        () -> "expected sanitized fragment <" + fragment + "> in: " + messages);
            }
            for (ILoggingEvent event : appender.list) {
                String message = event.getFormattedMessage();
                assertFalse(message.contains("\r") || message.contains("\n"),
                        () -> "raw line break reached the log: " + message);
            }
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            logger.setLevel(originalLevel);
        }
    }
}
