package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.AdminApi;
import com.campusactivity.planner.api.ApiRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.ObjectNode;

@RestController
@RequestMapping("/api/admin")
class AdminActivityController {
    private static final String[] ACTIVITY_FIELDS = {
            "title", "college", "category", "imageUrl", "startAt", "endAt", "location",
            "description", "organizer", "registrationDeadline", "capacity"
    };

    private final AdminActivityService activities;
    private final ApiRequest input;

    AdminActivityController(AdminActivityService activities, ApiRequest input) {
        this.activities = activities;
        this.input = input;
    }

    @AdminApi
    @GetMapping("/activities")
    AdminActivityViews.ActivityList list(HttpServletRequest request) {
        ApiRequest.noBody(request);
        var parameters = ApiRequest.query(request, "keyword", "college", "category", "startFrom", "startTo",
                "publicationStatus");
        return activities.list(AdminActivityFilter.from(parameters));
    }

    @AdminApi
    @PostMapping("/activities")
    @ResponseStatus(HttpStatus.CREATED)
    AdminActivity create(HttpServletRequest request) {
        ObjectNode body = input.body(request, ACTIVITY_FIELDS);
        ApiRequest.query(request);
        return activities.create(AdminActivityRules.activityInput(body));
    }

    @AdminApi
    @PutMapping("/activities/{activityId}")
    AdminActivity update(HttpServletRequest request, @PathVariable("activityId") String activityId) {
        ObjectNode body = input.body(request, ACTIVITY_FIELDS);
        ApiRequest.query(request);
        return activities.update(ApiRequest.activityId(activityId), AdminActivityRules.activityInput(body));
    }

    @AdminApi
    @PutMapping("/activities/{activityId}/publication-status")
    AdminActivity updatePublicationStatus(HttpServletRequest request,
                                          @PathVariable("activityId") String activityId) {
        ObjectNode body = input.body(request, "publicationStatus");
        ApiRequest.query(request);
        return activities.updatePublicationStatus(ApiRequest.activityId(activityId),
                AdminActivityRules.publicationStatus(body));
    }
}
