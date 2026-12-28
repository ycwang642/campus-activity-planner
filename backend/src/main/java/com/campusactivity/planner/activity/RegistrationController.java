package com.campusactivity.planner.activity;

import com.campusactivity.planner.api.ApiException;
import com.campusactivity.planner.api.ApiRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class RegistrationController {
    private final RegistrationService registrations;

    RegistrationController(RegistrationService registrations) {
        this.registrations = registrations;
    }

    @GetMapping("/activities/{activityId}/conflicts")
    RegistrationViews.Conflicts conflicts(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return registrations.conflicts(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @PutMapping("/me/activities/{activityId}")
    RegistrationViews.Result register(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        ApiRequest.noBody(request);
        var parameters = ApiRequest.query(request, "allowConflict");
        boolean allowConflict = switch (parameters.getOrDefault("allowConflict", "false")) {
            case "true" -> true;
            case "false" -> false;
            default -> throw ApiException.invalid("allowConflict", "是否接受时间冲突须为 true 或 false。");
        };
        return registrations.register(ApiRequest.userId(request), ApiRequest.activityId(activityId), allowConflict);
    }

    @DeleteMapping("/me/activities/{activityId}")
    RegistrationViews.Result cancel(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return registrations.cancel(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @GetMapping("/me/activities")
    ActivityViews.Items<ActivitySummary> plan(HttpServletRequest request) {
        ApiRequest.noBody(request);
        var parameters = ApiRequest.query(request, "status", "from", "to");
        return registrations.plan(ApiRequest.userId(request), PlanFilter.from(parameters));
    }

    @GetMapping("/me/activity-reminders")
    RegistrationViews.Reminders reminders(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return registrations.reminders(ApiRequest.userId(request));
    }
}
