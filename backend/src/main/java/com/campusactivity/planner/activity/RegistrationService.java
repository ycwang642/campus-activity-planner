package com.campusactivity.planner.activity;

import com.campusactivity.planner.activity.ActivitySummary.RegistrationClosedReason;
import com.campusactivity.planner.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

@Service
class RegistrationService {
    private final RegistrationRepository registrations;
    private final ActivityRepository activities;
    private final Clock clock;

    RegistrationService(RegistrationRepository registrations, ActivityRepository activities, Clock clock) {
        this.registrations = registrations;
        this.activities = activities;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RegistrationViews.Conflicts conflicts(long userId, long activityId) {
        if (!registrations.published(activityId)) {
            throw activityNotFound();
        }
        return new RegistrationViews.Conflicts(registrations.conflicts(userId, activityId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RegistrationViews.Result register(long userId, long activityId, boolean allowConflict) {
        var target = lockTargets(userId, activityId);
        if (!target.published()) {
            throw activityNotFound();
        }
        var now = utcNow();
        boolean registered = registrations.registered(userId, activityId);
        var current = result(activityId, target, now, registered);
        if (registered) {
            return current;
        }
        if (current.registrationClosedReason() == RegistrationClosedReason.REGISTRATION_CLOSED) {
            throw new ApiException(HttpStatus.CONFLICT, "REGISTRATION_CLOSED", "报名已截止。");
        }
        if (current.registrationClosedReason() == RegistrationClosedReason.REGISTRATION_FULL) {
            throw new ApiException(HttpStatus.CONFLICT, "REGISTRATION_FULL", "活动名额已满。");
        }
        if (!allowConflict) {
            var conflicts = registrations.conflicts(userId, activityId);
            if (!conflicts.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "SCHEDULE_CONFLICT", "与已报名活动时间冲突。",
                        new RegistrationViews.Conflicts(conflicts));
            }
        }
        registrations.insert(userId, activityId, now);
        return result(activityId, target, now, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RegistrationViews.Result cancel(long userId, long activityId) {
        var target = lockTargets(userId, activityId);
        var now = utcNow();
        registrations.delete(userId, activityId);
        return result(activityId, target, now, false);
    }

    @Transactional(readOnly = true)
    public ActivityViews.Items<ActivitySummary> plan(long userId, PlanFilter filter) {
        return new ActivityViews.Items<>(activities.plan(userId, utcNow(), filter));
    }

    @Transactional(readOnly = true)
    public RegistrationViews.Reminders reminders(long userId) {
        var now = utcNow();
        var today = now.atOffset(ZoneOffset.UTC).atZoneSameInstant(PlanFilter.PROJECT_ZONE).toLocalDate();
        var tomorrowStart = PlanFilter.midnightUtc(today.plusDays(1)).toInstant(ZoneOffset.UTC);
        // MySQL stores whole seconds. The first eligible start is strictly after now.
        var filter = new PlanFilter(null, now.plusSeconds(1), PlanFilter.midnightUtc(today.plusDays(2)));
        var todayItems = new ArrayList<ActivitySummary>();
        var tomorrowItems = new ArrayList<ActivitySummary>();
        for (var item : activities.plan(userId, now, filter)) {
            if (item.startAt().isBefore(tomorrowStart)) {
                todayItems.add(item);
            } else {
                tomorrowItems.add(item);
            }
        }
        return new RegistrationViews.Reminders(todayItems, tomorrowItems);
    }

    private RegistrationRepository.Target lockTargets(long userId, long activityId) {
        // Serialize schedule changes per user, then seat changes per activity (including admin edits).
        if (!registrations.lockUser(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录。");
        }
        return registrations.lockActivity(activityId).orElseThrow(RegistrationService::activityNotFound);
    }

    private RegistrationViews.Result result(long activityId, RegistrationRepository.Target target,
                                          LocalDateTime now, boolean registered) {
        long count = registrations.count(activityId);
        Long remaining = target.capacity() == null ? null : target.capacity() - count;
        RegistrationClosedReason reason = null;
        if (!now.isBefore(target.deadline())) {
            reason = RegistrationClosedReason.REGISTRATION_CLOSED;
        } else if (remaining != null && remaining == 0) {
            reason = RegistrationClosedReason.REGISTRATION_FULL;
        }
        return new RegistrationViews.Result(activityId, registered, count, remaining, reason == null, reason);
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.SECONDS), ZoneOffset.UTC);
    }

    private static ApiException activityNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ACTIVITY_NOT_FOUND", "活动不存在。");
    }
}
