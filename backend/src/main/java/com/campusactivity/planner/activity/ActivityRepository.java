package com.campusactivity.planner.activity;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class ActivityRepository {
    private static final String SUMMARY_SELECT = """
            SELECT a.id, a.title, a.category, a.college, a.image_url,
                   a.start_at, a.end_at, a.location, a.capacity, a.publication_status,
                   CASE WHEN :now < a.start_at THEN 'UPCOMING'
                        WHEN :now < a.end_at THEN 'ONGOING'
                        ELSE 'ENDED' END AS activity_status,
                   (enrollment.user_id IS NOT NULL) AS registered,
                   (favorite.user_id IS NOT NULL) AS favorited,
                   COALESCE(a.registration_deadline, a.start_at) AS registration_deadline,
                   COALESCE(totals.registration_count, 0) AS registration_count,
                   CASE WHEN a.capacity IS NULL THEN NULL
                        WHEN a.capacity <= COALESCE(totals.registration_count, 0) THEN 0
                        ELSE a.capacity - COALESCE(totals.registration_count, 0)
                   END AS remaining_capacity,
                   CASE WHEN :now >= COALESCE(a.registration_deadline, a.start_at)
                             THEN 'REGISTRATION_CLOSED'
                        WHEN a.capacity IS NOT NULL
                             AND a.capacity <= COALESCE(totals.registration_count, 0)
                             THEN 'REGISTRATION_FULL'
                        ELSE NULL END AS registration_closed_reason
            """;

    private static final String SUMMARY_FROM = """
            FROM activities AS a
            LEFT JOIN (
                SELECT activity_id, COUNT(*) AS registration_count
                FROM user_activity
                GROUP BY activity_id
            ) AS totals ON totals.activity_id = a.id
            LEFT JOIN user_activity AS enrollment
                ON enrollment.activity_id = a.id AND enrollment.user_id = :userId
            LEFT JOIN user_activity_favorites AS favorite
                ON favorite.activity_id = a.id AND favorite.user_id = :userId
            """;

    private static final String OVERLAPPING_ENROLLMENTS = """
            FROM user_activity AS existing
            JOIN activities AS enrolled ON enrolled.id = existing.activity_id
            WHERE existing.user_id = :userId
              AND enrolled.id <> target.id
              AND target.start_at < enrolled.end_at
              AND enrolled.start_at < target.end_at
            """;

    private final NamedParameterJdbcTemplate jdbc;

    ActivityRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<ActivitySummary> list(long userId, LocalDateTime now, ActivityFilter filter) {
        var parameters = snapshotParameters(userId, now);
        var predicates = new ArrayList<String>();
        predicates.add("target.publication_status = 'PUBLISHED'");
        if (!filter.keyword().isEmpty()) {
            String literal = filter.keyword().replace("!", "!!").replace("%", "!%").replace("_", "!_");
            predicates.add("target.title LIKE :keyword ESCAPE '!'");
            parameters.addValue("keyword", "%" + literal + "%");
        }
        addTextFilter(predicates, parameters, filter.category(), "category", "target.category = :category");
        addTextFilter(predicates, parameters, filter.college(), "college", "target.college = :college");
        if (filter.status() != null) {
            predicates.add("target.activity_status = :status");
            parameters.addValue("status", filter.status().name());
        }
        if (filter.fitSchedule()) {
            predicates.add("target.registered = 0");
            predicates.add("target.registration_closed_reason IS NULL");
            predicates.add("NOT EXISTS (SELECT 1\n" + OVERLAPPING_ENROLLMENTS + ")");
        }

        String where = predicates.isEmpty() ? "" : "WHERE " + String.join("\nAND ", predicates) + "\n";
        String orderBy = switch (filter.sort()) {
            case START_ASC -> "target.start_at ASC, target.id ASC";
            case START_DESC -> "target.start_at DESC, target.id ASC";
            case POPULAR_DESC -> "target.registration_count DESC, target.start_at ASC, target.id ASC";
        };
        String sql = "SELECT target.* FROM (\n" + SUMMARY_SELECT + SUMMARY_FROM + ") AS target\n"
                + where + "ORDER BY " + orderBy;
        return jdbc.query(sql, parameters, (row, index) -> mapSummary(row));
    }

    List<ActivitySummary> plan(long userId, LocalDateTime now, PlanFilter filter) {
        var parameters = snapshotParameters(userId, now);
        // Keep existing registrations visible even when an activity is no longer published.
        String sql = SUMMARY_SELECT + SUMMARY_FROM + "WHERE enrollment.user_id IS NOT NULL\n";
        if (filter.from() != null) {
            sql += "AND a.start_at >= :from AND a.start_at < :to\n";
            parameters.addValue("from", filter.from()).addValue("to", filter.to());
        }
        if (filter.status() != null) {
            sql += "HAVING activity_status = :status\n";
            parameters.addValue("status", filter.status().name());
        }
        return jdbc.query(sql + "ORDER BY a.start_at, a.id", parameters, (row, index) -> mapSummary(row));
    }

    List<String> categories() {
        return activityOptions("category");
    }

    List<String> colleges() {
        return activityOptions("college");
    }

    Optional<ActivityViews.Detail> detail(long userId, long activityId, LocalDateTime now) {
        String sql = SUMMARY_SELECT + ", a.description, a.organizer\n" + SUMMARY_FROM
                + "WHERE a.id = :activityId AND a.publication_status = 'PUBLISHED'";
        return jdbc.query(sql, snapshotParameters(userId, now).addValue("activityId", activityId),
                (row, index) -> new ActivityViews.Detail(mapSummary(row), row.getString("description"),
                        row.getString("organizer"))).stream().findFirst();
    }

    List<ActivityViews.Recent> recent(long userId, LocalDateTime now) {
        String sql = SUMMARY_SELECT + ", history.last_viewed_at\n" + SUMMARY_FROM + """
                JOIN user_activity_views AS history ON history.activity_id = a.id AND history.user_id = :userId
                WHERE a.publication_status = 'PUBLISHED'
                ORDER BY history.last_viewed_at DESC, a.id ASC
                LIMIT 20
                """;
        return jdbc.query(sql, snapshotParameters(userId, now),
                (row, index) -> new ActivityViews.Recent(mapSummary(row), readUtc(row, "last_viewed_at")));
    }

    List<ActivitySummary> favorites(long userId, LocalDateTime now) {
        String sql = SUMMARY_SELECT + SUMMARY_FROM + """
                WHERE favorite.user_id IS NOT NULL AND a.publication_status = 'PUBLISHED'
                ORDER BY favorite.favorited_at DESC, a.id ASC
                """;
        return jdbc.query(sql, snapshotParameters(userId, now), (row, index) -> mapSummary(row));
    }

    boolean lockUser(long userId) {
        return !jdbc.queryForList("SELECT id FROM users WHERE id = :userId FOR SHARE",
                Map.of("userId", userId), Long.class).isEmpty();
    }

    boolean lockActivity(long activityId) {
        return !jdbc.queryForList("SELECT id FROM activities WHERE id = :activityId FOR SHARE",
                Map.of("activityId", activityId), Long.class).isEmpty();
    }

    boolean lockPublishedActivity(long activityId) {
        return !jdbc.queryForList("""
                SELECT id FROM activities
                WHERE id = :activityId AND publication_status = 'PUBLISHED'
                FOR SHARE
                """, Map.of("activityId", activityId), Long.class).isEmpty();
    }

    void recordView(long userId, long activityId, LocalDateTime viewedAt) {
        jdbc.update("""
                INSERT INTO user_activity_views (user_id, activity_id, last_viewed_at)
                VALUES (:userId, :activityId, :viewedAt)
                ON DUPLICATE KEY UPDATE last_viewed_at = GREATEST(last_viewed_at, :viewedAt)
                """, Map.of("userId", userId, "activityId", activityId, "viewedAt", viewedAt));
    }

    void favorite(long userId, long activityId, LocalDateTime favoritedAt) {
        jdbc.update("""
                INSERT INTO user_activity_favorites (user_id, activity_id, favorited_at)
                VALUES (:userId, :activityId, :favoritedAt)
                ON DUPLICATE KEY UPDATE favorited_at = user_activity_favorites.favorited_at
                """, Map.of("userId", userId, "activityId", activityId, "favoritedAt", favoritedAt));
    }

    void removeFavorite(long userId, long activityId) {
        jdbc.update("DELETE FROM user_activity_favorites WHERE user_id = :userId AND activity_id = :activityId",
                Map.of("userId", userId, "activityId", activityId));
    }

    private List<String> activityOptions(String column) {
        // Both callers supply fixed column names. GROUP BY and ORDER BY use the column's database collation.
        String sql = """
                SELECT chosen.%1$s
                FROM activities AS chosen
                JOIN (SELECT MIN(id) AS id FROM activities
                      WHERE publication_status = 'PUBLISHED'
                      GROUP BY %1$s) AS first_record
                    ON first_record.id = chosen.id
                WHERE chosen.publication_status = 'PUBLISHED'
                ORDER BY chosen.%1$s ASC
                """.formatted(column);
        return jdbc.queryForList(sql, Map.of(), String.class);
    }

    private static void addTextFilter(List<String> predicates, MapSqlParameterSource parameters, String value,
                                      String name, String predicate) {
        if (!value.isEmpty()) {
            predicates.add(predicate);
            parameters.addValue(name, value);
        }
    }

    private static MapSqlParameterSource snapshotParameters(long userId, LocalDateTime now) {
        return new MapSqlParameterSource().addValue("userId", userId).addValue("now", now);
    }

    private static ActivitySummary mapSummary(ResultSet row) throws SQLException {
        String closedReason = row.getString("registration_closed_reason");
        return new ActivitySummary(
                row.getLong("id"), row.getString("title"), row.getString("category"), row.getString("college"),
                row.getString("image_url"), readUtc(row, "start_at"), readUtc(row, "end_at"), row.getString("location"),
                row.getString("publication_status"), ActivitySummary.Status.valueOf(row.getString("activity_status")),
                row.getBoolean("registered"),
                row.getBoolean("favorited"), readUtc(row, "registration_deadline"), row.getObject("capacity", Long.class),
                row.getLong("registration_count"), row.getObject("remaining_capacity", Long.class),
                closedReason == null ? null : ActivitySummary.RegistrationClosedReason.valueOf(closedReason)
        );
    }

    private static Instant readUtc(ResultSet row, String column) throws SQLException {
        return row.getObject(column, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }
}
