package com.campusactivity.planner.admin;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Repository
class AdminReportRepository {
    private final NamedParameterJdbcTemplate jdbc;

    AdminReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<AdminReportViews.Registration> registrations(long activityId) {
        return jdbc.query("""
                SELECT u.id, u.username, u.display_name, ua.registered_at
                FROM user_activity AS ua
                JOIN users AS u ON u.id = ua.user_id
                WHERE ua.activity_id = :activityId
                ORDER BY ua.registered_at, u.id
                """, Map.of("activityId", activityId), (row, index) -> new AdminReportViews.Registration(
                row.getLong("id"), row.getString("username"), row.getString("display_name"),
                row.getObject("registered_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)));
    }

    List<AdminReportViews.College> byCollege() {
        return jdbc.query(groupedCounts("college"), Map.of(), (row, index) -> new AdminReportViews.College(
                row.getString("college"), row.getLong("activity_count"), row.getLong("registration_count")));
    }

    List<AdminReportViews.Category> byCategory() {
        return jdbc.query(groupedCounts("category"), Map.of(), (row, index) -> new AdminReportViews.Category(
                row.getString("category"), row.getLong("activity_count"), row.getLong("registration_count")));
    }

    private static String groupedCounts(String column) {
        // Only the two fixed column names above are interpolated. Include zero-registration activities.
        return """
                SELECT a.%1$s, COUNT(DISTINCT a.id) AS activity_count, COUNT(ua.user_id) AS registration_count
                FROM activities AS a
                LEFT JOIN user_activity AS ua ON ua.activity_id = a.id
                GROUP BY a.%1$s
                ORDER BY a.%1$s
                """.formatted(column);
    }
}
