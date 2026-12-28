package com.campusactivity.planner.activity;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class RegistrationRepository {
    private final NamedParameterJdbcTemplate jdbc;

    RegistrationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Target(boolean published, LocalDateTime deadline, Long capacity) {
    }

    boolean lockUser(long userId) {
        return !jdbc.queryForList("SELECT id FROM users WHERE id = :userId FOR UPDATE",
                Map.of("userId", userId), Long.class).isEmpty();
    }

    Optional<Target> lockActivity(long activityId) {
        return jdbc.query("""
                SELECT publication_status, COALESCE(registration_deadline, start_at) AS deadline, capacity
                FROM activities WHERE id = :activityId FOR UPDATE
                """, Map.of("activityId", activityId), (row, index) -> new Target(
                "PUBLISHED".equals(row.getString("publication_status")),
                row.getObject("deadline", LocalDateTime.class), row.getObject("capacity", Long.class)))
                .stream().findFirst();
    }

    boolean published(long activityId) {
        return !jdbc.queryForList("""
                SELECT id FROM activities WHERE id = :activityId AND publication_status = 'PUBLISHED'
                """, Map.of("activityId", activityId), Long.class).isEmpty();
    }

    List<RegistrationViews.Conflict> conflicts(long userId, long activityId) {
        return jdbc.query("""
                SELECT enrolled.id, enrolled.title, enrolled.start_at, enrolled.end_at
                FROM user_activity AS existing
                JOIN activities AS enrolled ON enrolled.id = existing.activity_id
                JOIN activities AS target ON target.id = :activityId
                WHERE existing.user_id = :userId AND enrolled.id <> target.id
                  AND target.start_at < enrolled.end_at AND enrolled.start_at < target.end_at
                ORDER BY enrolled.start_at, enrolled.id
                """, Map.of("activityId", activityId, "userId", userId), (row, index) ->
                new RegistrationViews.Conflict(row.getLong("id"), row.getString("title"),
                        row.getObject("start_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        row.getObject("end_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)));
    }

    boolean registered(long userId, long activityId) {
        return !jdbc.queryForList("""
                SELECT user_id FROM user_activity WHERE user_id = :userId AND activity_id = :activityId
                """, Map.of("activityId", activityId, "userId", userId), Long.class).isEmpty();
    }

    long count(long activityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_activity WHERE activity_id = :activityId",
                Map.of("activityId", activityId), Long.class);
    }

    void insert(long userId, long activityId, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO user_activity (user_id, activity_id, registered_at)
                VALUES (:userId, :activityId, :now)
                """, Map.of("userId", userId, "activityId", activityId, "now", now));
    }

    void delete(long userId, long activityId) {
        jdbc.update("DELETE FROM user_activity WHERE user_id = :userId AND activity_id = :activityId",
                Map.of("userId", userId, "activityId", activityId));
    }
}
