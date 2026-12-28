package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class AdminReportService {
    private final AdminActivityRepository activities;
    private final AdminReportRepository reports;

    AdminReportService(AdminActivityRepository activities, AdminReportRepository reports) {
        this.activities = activities;
        this.reports = reports;
    }

    AdminReportViews.Roster registrations(long activityId) {
        if (activities.find(activityId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ACTIVITY_NOT_FOUND", "活动不存在。");
        }
        var items = reports.registrations(activityId);
        return new AdminReportViews.Roster(activityId, items.size(), items);
    }

    AdminReportViews.Statistics statistics() {
        var colleges = reports.byCollege();
        long activityTotal = colleges.stream().mapToLong(AdminReportViews.College::activityCount).sum();
        long registrationTotal = colleges.stream().mapToLong(AdminReportViews.College::registrationCount).sum();
        return new AdminReportViews.Statistics(activityTotal, registrationTotal, colleges, reports.byCategory());
    }
}
