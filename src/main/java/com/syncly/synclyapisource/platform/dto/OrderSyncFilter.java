package com.syncly.synclyapisource.platform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderSyncFilter {
    private OffsetDateTime from;
    private OffsetDateTime to;
    /** Platform-native status to filter by; null means all statuses. */
    private String platformStatus;
}
