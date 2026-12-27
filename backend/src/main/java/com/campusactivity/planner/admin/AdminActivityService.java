package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
class AdminActivityService {
    private final AdminActivityRepository activities;

    AdminActivityService(AdminActivityRepository activities) {
        this.activities = activities;
    }

    @Transactional(readOnly = true)
    AdminActivityViews.ActivityList list(AdminActivityFilter filter) {
        return new AdminActivityViews.ActivityList(activities.list(filter));
    }

    @Transactional
    AdminActivity create(AdminActivityInput input) {
        long id = activities.insert(input);
        return findOrThrow(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    AdminActivity update(long activityId, AdminActivityInput input) {
        lockOrThrow(activityId);
        long currentRegistrations = activities.registrationCount(activityId);
        if (input.capacity() != null && input.capacity() < currentRegistrations) {
            throw new ApiException(HttpStatus.CONFLICT, "CAPACITY_BELOW_REGISTRATIONS",
                    "新的报名名额不能低于当前有效报名人数。");
        }
        activities.update(activityId, input);
        return findOrThrow(activityId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    AdminActivity updatePublicationStatus(long activityId, AdminActivity.PublicationStatus status) {
        lockOrThrow(activityId);
        activities.updatePublicationStatus(activityId, status);
        return findOrThrow(activityId);
    }

    private void lockOrThrow(long activityId) {
        if (!activities.lock(activityId)) {
            throw activityNotFound();
        }
    }

    private AdminActivity findOrThrow(long activityId) {
        return activities.find(activityId).orElseThrow(AdminActivityService::activityNotFound);
    }

    private static ApiException activityNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ACTIVITY_NOT_FOUND", "活动不存在。");
    }
}
