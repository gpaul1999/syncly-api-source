package com.syncly.synclyapisource.order.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

@Data
public class OrderListFilter {

    private String status;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime to;

    /** Maximum results to return (default 50, max 200). */
    private int limit = 50;

    public int getSafeLimit() {
        return Math.min(Math.max(limit, 1), 200);
    }
}
