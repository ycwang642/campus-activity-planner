package com.campusactivity.planner.activity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.time.Instant;
import java.util.List;

final class ActivityViews {
    private ActivityViews() {
    }

    record ActivityList(List<ActivitySummary> items, List<String> categories, List<String> colleges) {
    }

    record Detail(@JsonUnwrapped ActivitySummary summary, String description, String organizer) {
    }

    record Recent(@JsonUnwrapped ActivitySummary summary,
                  @JsonFormat(shape = JsonFormat.Shape.STRING) Instant lastViewedAt) {
    }

    record Items<T>(List<T> items) {
    }

    record FavoriteResult(long activityId, boolean favorited) {
    }
}
