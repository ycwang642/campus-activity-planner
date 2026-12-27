package com.campusactivity.planner.activity;

import com.campusactivity.planner.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Service
class ActivityService {
    private final ActivityRepository activities;
    private final Clock clock;

    ActivityService(ActivityRepository activities, Clock clock) {
        this.activities = activities;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ActivityViews.ActivityList list(long userId, ActivityFilter filter) {
        LocalDateTime now = utcNow();
        return new ActivityViews.ActivityList(activities.list(userId, now, filter),
                activities.categories(), activities.colleges());
    }

    @Transactional(readOnly = true)
    public ActivityViews.Detail detail(long userId, long activityId) {
        return activities.detail(userId, activityId, utcNow()).orElseThrow(ActivityService::activityNotFound);
    }

    @Transactional(readOnly = true)
    public ActivityViews.Items<ActivityViews.Recent> recent(long userId) {
        return new ActivityViews.Items<>(activities.recent(userId, utcNow()));
    }

    @Transactional(readOnly = true)
    public ActivityViews.Items<ActivitySummary> favorites(long userId) {
        return new ActivityViews.Items<>(activities.favorites(userId, utcNow()));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void recordView(long userId, long activityId) {
        LocalDateTime viewedAt = utcNow();
        lockRelationTargets(userId, activityId);
        activities.recordView(userId, activityId, viewedAt);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ActivityViews.FavoriteResult favorite(long userId, long activityId) {
        lockRelationTargets(userId, activityId);
        activities.favorite(userId, activityId, utcNow());
        return new ActivityViews.FavoriteResult(activityId, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ActivityViews.FavoriteResult removeFavorite(long userId, long activityId) {
        if (!activities.lockUser(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录");
        }
        if (!activities.lockActivity(activityId)) {
            throw activityNotFound();
        }
        activities.removeFavorite(userId, activityId);
        return new ActivityViews.FavoriteResult(activityId, false);
    }

    private void lockRelationTargets(long userId, long activityId) {
        // Keep the same locking order as registration while holding the targets against deletion.
        if (!activities.lockUser(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录");
        }
        if (!activities.lockPublishedActivity(activityId)) {
            throw activityNotFound();
        }
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.SECONDS), ZoneOffset.UTC);
    }

    private static ApiException activityNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ACTIVITY_NOT_FOUND", "活动不存在");
    }
}
