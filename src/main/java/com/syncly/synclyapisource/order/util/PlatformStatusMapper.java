package com.syncly.synclyapisource.order.util;

import com.syncly.synclyapisource.order.enums.OrderStatus;

public final class PlatformStatusMapper {

    private PlatformStatusMapper() {}

    public static OrderStatus fromShopee(String shopeeStatus) {
        if (shopeeStatus == null) return OrderStatus.PENDING;
        return switch (shopeeStatus.toUpperCase()) {
            case "UNPAID"                       -> OrderStatus.PENDING;
            case "READY_TO_SHIP", "PROCESSED",
                 "RETRY_SHIP", "ACCEPTED"       -> OrderStatus.CONFIRMED;
            case "SHIPPED"                      -> OrderStatus.SHIPPING;
            case "COMPLETED"                    -> OrderStatus.DELIVERED;
            case "CANCELLED"                    -> OrderStatus.CANCELLED;
            case "IN_CANCEL", "TO_RETURN",
                 "TO_CONFIRM_RECEIVE"           -> OrderStatus.RETURNING;
            default                             -> OrderStatus.PENDING;
        };
    }

    public static OrderStatus fromTiktok(String tiktokStatus) {
        if (tiktokStatus == null) return OrderStatus.PENDING;
        return switch (tiktokStatus.toUpperCase()) {
            case "AWAITING_PAYMENT", "UNPAID"                     -> OrderStatus.PENDING;
            case "AWAITING_SHIPMENT", "AWAITING_COLLECTION",
                 "ON_HOLD"                                         -> OrderStatus.CONFIRMED;
            case "SHIPPED", "IN_TRANSIT"                          -> OrderStatus.SHIPPING;
            case "DELIVERED"                                      -> OrderStatus.DELIVERED;
            case "CANCELLED", "CANCEL_UNPAID"                     -> OrderStatus.CANCELLED;
            case "RETURN_REQUESTED", "RETURNING",
                 "RETURN_COMPLETED", "PARTIAL_RETURN_COMPLETED"   -> OrderStatus.RETURNING;
            default                                               -> OrderStatus.PENDING;
        };
    }
}
