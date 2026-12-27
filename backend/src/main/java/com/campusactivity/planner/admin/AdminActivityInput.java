package com.campusactivity.planner.admin;

import java.time.LocalDateTime;

record AdminActivityInput(
        String title,
        String college,
        String category,
        String imageUrl,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String location,
        String description,
        String organizer,
        LocalDateTime registrationDeadline,
        Long capacity
) {
}
