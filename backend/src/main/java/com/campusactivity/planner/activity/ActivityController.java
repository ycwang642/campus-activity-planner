package com.campusactivity.planner.activity;

import com.campusactivity.planner.api.ApiRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ActivityController {
    private final ActivityService activities;

    ActivityController(ActivityService activities) {
        this.activities = activities;
    }

    @GetMapping("/activities")
    ActivityViews.ActivityList list(HttpServletRequest request) {
        ApiRequest.noBody(request);
        var parameters = ApiRequest.query(request, "keyword", "category", "college", "status", "sort", "fitSchedule");
        return activities.list(ApiRequest.userId(request), ActivityFilter.from(parameters));
    }

    @GetMapping("/activities/{activityId}")
    ActivityViews.Detail detail(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        validateEmptyRequest(request);
        return activities.detail(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @PostMapping("/me/recent-activities/{activityId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void recordView(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        validateEmptyRequest(request);
        activities.recordView(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @GetMapping("/me/recent-activities")
    ActivityViews.Items<ActivityViews.Recent> recent(HttpServletRequest request) {
        validateEmptyRequest(request);
        return activities.recent(ApiRequest.userId(request));
    }

    @PutMapping("/me/favorite-activities/{activityId}")
    ActivityViews.FavoriteResult favorite(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        validateEmptyRequest(request);
        return activities.favorite(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @DeleteMapping("/me/favorite-activities/{activityId}")
    ActivityViews.FavoriteResult removeFavorite(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        validateEmptyRequest(request);
        return activities.removeFavorite(ApiRequest.userId(request), ApiRequest.activityId(activityId));
    }

    @GetMapping("/me/favorite-activities")
    ActivityViews.Items<ActivitySummary> favorites(HttpServletRequest request) {
        validateEmptyRequest(request);
        return activities.favorites(ApiRequest.userId(request));
    }

    private static void validateEmptyRequest(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
    }
}
