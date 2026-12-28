package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.AdminApi;
import com.campusactivity.planner.api.ApiRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
class AdminReportController {
    private final AdminReportService reports;

    AdminReportController(AdminReportService reports) {
        this.reports = reports;
    }

    @AdminApi
    @GetMapping("/activities/{activityId}/registrations")
    AdminReportViews.Roster registrations(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return reports.registrations(ApiRequest.activityId(activityId));
    }

    @AdminApi
    @GetMapping("/statistics")
    AdminReportViews.Statistics statistics(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return reports.statistics();
    }
}
