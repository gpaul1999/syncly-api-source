package com.syncly.synclyapisource.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Auth
    AUTH_INVALID_CREDENTIALS("AUTH_INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED),
    AUTH_TOKEN_EXPIRED("AUTH_TOKEN_EXPIRED", "Token has expired", HttpStatus.UNAUTHORIZED),
    AUTH_TOKEN_INVALID("AUTH_TOKEN_INVALID", "Invalid token", HttpStatus.UNAUTHORIZED),
    AUTH_EMAIL_ALREADY_EXISTS("AUTH_EMAIL_ALREADY_EXISTS", "Email already exists", HttpStatus.CONFLICT),
    AUTH_USER_NOT_FOUND("AUTH_USER_NOT_FOUND", "User not found", HttpStatus.NOT_FOUND),
    AUTH_WRONG_CURRENT_PASSWORD("AUTH_WRONG_CURRENT_PASSWORD", "Current password is incorrect", HttpStatus.UNPROCESSABLE_ENTITY),
    AUTH_SAME_PASSWORD("AUTH_SAME_PASSWORD", "New password must differ from current password", HttpStatus.UNPROCESSABLE_ENTITY),
    AUTH_RESET_TOKEN_INVALID("AUTH_RESET_TOKEN_INVALID", "Password reset link is invalid or has expired", HttpStatus.BAD_REQUEST),

    // Shop
    SHOP_NOT_FOUND("SHOP_NOT_FOUND", "Shop not found", HttpStatus.NOT_FOUND),
    SHOP_TOKEN_EXPIRED("SHOP_TOKEN_EXPIRED", "Shop access token expired, please reconnect", HttpStatus.UNAUTHORIZED),
    SHOP_ALREADY_CONNECTED("SHOP_ALREADY_CONNECTED", "This shop is already connected", HttpStatus.CONFLICT),
    SHOP_FORBIDDEN("SHOP_FORBIDDEN", "You do not have access to this shop", HttpStatus.FORBIDDEN),

    // Order
    ORDER_NOT_FOUND("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND),

    // Inventory
    INVENTORY_NOT_FOUND("INVENTORY_NOT_FOUND", "Inventory record not found", HttpStatus.NOT_FOUND),
    INVENTORY_INSUFFICIENT("INVENTORY_INSUFFICIENT", "Insufficient inventory to fulfill order", HttpStatus.CONFLICT),

    // Product
    PRODUCT_NOT_FOUND("PRODUCT_NOT_FOUND", "Product not found", HttpStatus.NOT_FOUND),

    // Notification
    NOTIFICATION_SETTINGS_NOT_FOUND("NOTIFICATION_SETTINGS_NOT_FOUND", "Notification settings not found", HttpStatus.NOT_FOUND),
    NOTIFICATION_CHANNEL_NOT_CONFIGURED("NOTIFICATION_CHANNEL_NOT_CONFIGURED", "Notification channel is not configured", HttpStatus.BAD_REQUEST),
    NOTIFICATION_CHANNEL_INVALID("NOTIFICATION_CHANNEL_INVALID", "Invalid notification channel", HttpStatus.BAD_REQUEST),

    // Shipment
    SHIPMENT_NOT_FOUND("SHIPMENT_NOT_FOUND", "Shipment not found", HttpStatus.NOT_FOUND),
    SHIPMENT_ALREADY_EXISTS("SHIPMENT_ALREADY_EXISTS", "Shipment already exists for this order", HttpStatus.CONFLICT),
    SHIPMENT_CANNOT_CANCEL("SHIPMENT_CANNOT_CANCEL", "Shipment cannot be cancelled in its current state", HttpStatus.CONFLICT),
    SHIPMENT_CARRIER_ERROR("SHIPMENT_CARRIER_ERROR", "Carrier API returned an error", HttpStatus.BAD_GATEWAY),
    SHIPMENT_CARRIER_NOT_CONFIGURED("SHIPMENT_CARRIER_NOT_CONFIGURED", "Carrier is not configured", HttpStatus.BAD_REQUEST),
    SHIPMENT_WEBHOOK_INVALID_SIGNATURE("SHIPMENT_WEBHOOK_INVALID_SIGNATURE", "Webhook signature is invalid", HttpStatus.UNAUTHORIZED),

    // OAuth
    OAUTH_STATE_INVALID("OAUTH_STATE_INVALID", "Invalid or expired OAuth state", HttpStatus.BAD_REQUEST),
    PLATFORM_NOT_SUPPORTED("PLATFORM_NOT_SUPPORTED", "Platform not supported", HttpStatus.BAD_REQUEST),

    // General
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND", "Resource not found", HttpStatus.NOT_FOUND),
    VALIDATION_ERROR("VALIDATION_ERROR", "Validation failed", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED("UNAUTHORIZED", "Unauthorized", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("FORBIDDEN", "Forbidden", HttpStatus.FORBIDDEN),
    INTERNAL_ERROR("INTERNAL_ERROR", "Internal server error", HttpStatus.INTERNAL_SERVER_ERROR),
    PLATFORM_API_ERROR("PLATFORM_API_ERROR", "Platform API call failed", HttpStatus.BAD_GATEWAY),
    RATE_LIMIT_EXCEEDED("RATE_LIMIT_EXCEEDED", "Too many requests, please slow down", HttpStatus.TOO_MANY_REQUESTS),
    IDEMPOTENCY_CONFLICT("IDEMPOTENCY_CONFLICT", "A request with this Idempotency-Key is already in progress", HttpStatus.CONFLICT);

    private final String code;
    private final String message;
    private final HttpStatus status;
}
