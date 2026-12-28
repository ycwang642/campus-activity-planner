package com.campusactivity.planner.activity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

final class RegistrationViews {
    private RegistrationViews() {
    }

    record Conflict(long id, String title,
                    @JsonFormat(shape = JsonFormat.Shape.STRING) Instant startAt,
                    @JsonFormat(shape = JsonFormat.Shape.STRING) Instant endAt) {
    }

    record Conflicts(List<Conflict> conflicts) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    record Result(long activityId, boolean registered, long registrationCount, Long remainingCapacity,
                  boolean registrationOpen, ActivitySummary.RegistrationClosedReason registrationClosedReason) {
    }

    record Reminders(List<ActivitySummary> today, List<ActivitySummary> tomorrow) {
    }
}
