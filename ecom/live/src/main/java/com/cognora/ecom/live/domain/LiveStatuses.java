package com.cognora.ecom.live.domain;

/**
 * 直播域的状态与类型常量。
 */
public final class LiveStatuses {

    public static final String ROOM_PENDING = "PENDING";
    public static final String ROOM_LIVE = "LIVE";
    public static final String ROOM_ENDED = "ENDED";

    public static final String TIP_PENDING = "PENDING";
    public static final String TIP_PAID = "PAID";
    public static final String TIP_CANCELLED = "CANCELLED";
    public static final String TIP_REFUNDED = "REFUNDED";

    public static final String REVIEW_PENDING = "PENDING";
    public static final String REVIEW_APPROVED = "APPROVED";
    public static final String REVIEW_REJECTED = "REJECTED";

    public static final String PRODUCT_ON_SHELF = "ON_SHELF";
    public static final String PRODUCT_OFF_SHELF = "OFF_SHELF";

    public static final String MESSAGE_CHAT = "CHAT";
    public static final String MESSAGE_GIFT = "GIFT";
    public static final String MESSAGE_SYSTEM = "SYSTEM";
    public static final String MESSAGE_PRODUCT = "PRODUCT";

    private LiveStatuses() {
    }
}
