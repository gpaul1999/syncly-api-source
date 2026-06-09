package com.syncly.synclyapisource.inventory.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("inventory_logs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryLog {

    @Id
    private UUID id;

    private UUID productId;
    /** Positive = restock / release, negative = sold / reserved deduction. */
    private int change;
    /** ORDER_CONFIRMED | ORDER_CANCELLED | ORDER_DELIVERED | MANUAL | RESTOCK */
    private String reason;
    private UUID orderId;
    private OffsetDateTime createdAt;
}
