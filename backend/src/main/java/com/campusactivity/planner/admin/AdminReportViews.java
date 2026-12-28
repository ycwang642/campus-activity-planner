package com.campusactivity.planner.admin;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.List;

final class AdminReportViews {
    private AdminReportViews() {
    }

    record Registration(long userId, String username, String displayName,
                        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant registeredAt) {
    }

    record Roster(long activityId, long registrationCount, List<Registration> items) {
    }

    record College(String college, long activityCount, long registrationCount) {
    }

    record Category(String category, long activityCount, long registrationCount) {
    }

    record Statistics(long activityTotal, long registrationTotal, List<College> byCollege, List<Category> byCategory) {
    }
}
