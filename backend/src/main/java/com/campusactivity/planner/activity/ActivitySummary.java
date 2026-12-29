package com.campusactivity.planner.activity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record ActivitySummary(
        long id,
        String title,
        String category,
        String college,
        String imageUrl,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant startAt,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant endAt,
        String location,
        String publicationStatus,
        Status status,
        boolean registered,
        boolean favorited,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant registrationDeadline,
        Long capacity,
        long registrationCount,
        Long remainingCapacity,
        RegistrationClosedReason registrationClosedReason
) {
    @JsonProperty("registrationOpen")
    public boolean registrationOpen() {
        return registrationClosedReason == null;
    }

    public enum Status {
        UPCOMING, ONGOING, ENDED
    }

    public enum RegistrationClosedReason {
        REGISTRATION_CLOSED, REGISTRATION_FULL
    }
}
