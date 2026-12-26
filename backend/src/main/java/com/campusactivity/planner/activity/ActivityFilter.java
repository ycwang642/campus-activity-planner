package com.campusactivity.planner.activity;

import com.campusactivity.planner.api.ApiException;

import java.util.Map;

record ActivityFilter(
        String keyword, String category, String college, ActivitySummary.Status status, Sort sort, boolean fitSchedule
) {
    static ActivityFilter from(Map<String, String> parameters) {
        String keyword = optionalText(parameters, "keyword", 100);
        String category = optionalText(parameters, "category", 32);
        String college = optionalText(parameters, "college", 100);
        ActivitySummary.Status status = status(parameters.get("status"));
        Sort sort = switch (parameters.getOrDefault("sort", "start_asc")) {
            case "start_asc" -> Sort.START_ASC;
            case "start_desc" -> Sort.START_DESC;
            case "popular_desc" -> Sort.POPULAR_DESC;
            default -> throw ApiException.invalid("sort", "排序方式无效");
        };
        boolean fitSchedule = switch (parameters.getOrDefault("fitSchedule", "false")) {
            case "true" -> true;
            case "false" -> false;
            default -> throw ApiException.invalid("fitSchedule", "合适时间筛选应为 true 或 false");
        };
        return new ActivityFilter(keyword, category, college, status, sort, fitSchedule);
    }

    private static String optionalText(Map<String, String> parameters, String name, int maxLength) {
        String value = parameters.getOrDefault(name, "").strip();
        if (value.codePointCount(0, value.length()) > maxLength) {
            throw ApiException.invalid(name, "最多可输入 " + maxLength + " 个字符");
        }
        return value;
    }

    private static ActivitySummary.Status status(String value) {
        if (value == null) {
            return null;
        }
        try {
            return ActivitySummary.Status.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw ApiException.invalid("status", "活动状态无效");
        }
    }

    enum Sort {
        START_ASC, START_DESC, POPULAR_DESC
    }
}
