package com.campusactivity.planner.admin;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AdminActivity(
        long id,
        String title,
        String college,
        String category,
        String imageUrl,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant startAt,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant endAt,
        String location,
        String description,
        String organizer,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant registrationDeadline,
        Long capacity,
        PublicationStatus publicationStatus,
        long registrationCount
) {
    public enum PublicationStatus {
        DRAFT, PUBLISHED, UNPUBLISHED
    }
}
