package com.campusactivity.planner.activity;

import com.campusactivity.planner.api.ApiException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Map;

record PlanFilter(ActivitySummary.Status status, LocalDateTime from, LocalDateTime to) {
    static final ZoneId PROJECT_ZONE = ZoneId.of("Asia/Shanghai");

    static PlanFilter from(Map<String, String> parameters) {
        var status = ActivityFilter.from(parameters).status();
        if (!parameters.containsKey("from") && !parameters.containsKey("to")) {
            return new PlanFilter(status, null, null);
        }
        LocalDate from = date(parameters.get("from"), "from");
        LocalDate to = date(parameters.get("to"), "to");
        if (!from.isBefore(to)) {
            throw ApiException.invalid("to", "结束日期必须晚于起始日期。");
        }
        return new PlanFilter(status, midnightUtc(from), midnightUtc(to));
    }

    static LocalDateTime midnightUtc(LocalDate date) {
        return date.atStartOfDay(PROJECT_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static LocalDate date(String value, String field) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || value.startsWith("0000")) {
            throw ApiException.invalid(field, "请同时提供 YYYY-MM-DD 格式的起止日期。");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw ApiException.invalid(field, "请提供有效的公历日期。");
        }
    }
}
