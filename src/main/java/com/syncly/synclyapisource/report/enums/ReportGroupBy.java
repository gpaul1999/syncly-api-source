package com.syncly.synclyapisource.report.enums;

public enum ReportGroupBy {
    DAY, WEEK, MONTH;

    public String toTruncUnit() {
        return name().toLowerCase();
    }
}
