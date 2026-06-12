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

    private int limit = 50;
    private String cursor;

    public int getSafeLimit() {
        return Math.min(Math.max(limit, 1), 200);
    }
}
