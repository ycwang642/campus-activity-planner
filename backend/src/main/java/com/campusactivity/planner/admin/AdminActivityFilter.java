package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.ApiException;

import java.time.LocalDateTime;
import java.util.Map;

record AdminActivityFilter(
        String keyword,
        String college,
        String category,
        LocalDateTime startFrom,
        LocalDateTime startTo,
        AdminActivity.PublicationStatus publicationStatus
) {
    static AdminActivityFilter from(Map<String, String> parameters) {
        LocalDateTime startFrom = AdminActivityRules.optionalQueryUtc(parameters, "startFrom");
        LocalDateTime startTo = AdminActivityRules.optionalQueryUtc(parameters, "startTo");
        if (startFrom != null && startTo != null && !startFrom.isBefore(startTo)) {
            throw ApiException.invalid("startTo", "startTo 必须晚于 startFrom。");
        }
        return new AdminActivityFilter(
                AdminActivityRules.queryText(parameters, "keyword", 100),
                AdminActivityRules.queryText(parameters, "college", 100),
                AdminActivityRules.queryText(parameters, "category", 32),
                startFrom,
                startTo,
                AdminActivityRules.optionalPublicationStatus(parameters));
    }
}
