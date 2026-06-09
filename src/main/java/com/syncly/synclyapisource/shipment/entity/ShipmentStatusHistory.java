package com.syncly.synclyapisource.shipment.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("shipment_status_history")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentStatusHistory {

    @Id
    private UUID id;

    private UUID shipmentId;
    private String fromStatus;
    private String toStatus;
    private String description;
    private OffsetDateTime createdAt;
}
