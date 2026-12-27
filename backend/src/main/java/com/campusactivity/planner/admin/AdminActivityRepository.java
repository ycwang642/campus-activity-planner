package com.campusactivity.planner.admin;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class AdminActivityRepository {
    private static final String SELECT = """
            SELECT a.id, a.title, a.college, a.category, a.image_url,
                   a.start_at, a.end_at, a.location, a.description, a.organizer,
                   a.registration_deadline, a.capacity, a.publication_status,
                   COUNT(ua.user_id) AS registration_count
            FROM activities AS a
            LEFT JOIN user_activity AS ua ON ua.activity_id = a.id
            """;

    private static final String GROUP_BY = """
            GROUP BY a.id, a.title, a.college, a.category, a.image_url,
                     a.start_at, a.end_at, a.location, a.description, a.organizer,
                     a.registration_deadline, a.capacity, a.publication_status
            """;

    private final NamedParameterJdbcTemplate jdbc;

    AdminActivityRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<AdminActivity> list(AdminActivityFilter filter) {
        var predicates = new ArrayList<String>();
        var parameters = new MapSqlParameterSource();
        addContainsFilter(predicates, parameters, filter.keyword(), "keyword", "a.title LIKE :keyword ESCAPE '!'");
        addEqualsFilter(predicates, parameters, filter.college(), "college", "a.college = :college");
        addEqualsFilter(predicates, parameters, filter.category(), "category", "a.category = :category");
        if (filter.startFrom() != null) {
            predicates.add("a.start_at >= :startFrom");
            parameters.addValue("startFrom", filter.startFrom());
        }
        if (filter.startTo() != null) {
            predicates.add("a.start_at < :startTo");
            parameters.addValue("startTo", filter.startTo());
        }
        if (filter.publicationStatus() != null) {
            predicates.add("a.publication_status = :publicationStatus");
            parameters.addValue("publicationStatus", filter.publicationStatus().name());
        }
        String where = predicates.isEmpty() ? "" : "WHERE " + String.join("\nAND ", predicates) + "\n";
        String sql = SELECT + where + GROUP_BY + "ORDER BY a.start_at ASC, a.id ASC";
        return jdbc.query(sql, parameters, (row, index) -> map(row));
    }

    Optional<AdminActivity> find(long activityId) {
        String sql = SELECT + "WHERE a.id = :activityId\n" + GROUP_BY;
        return jdbc.query(sql, Map.of("activityId", activityId), (row, index) -> map(row))
                .stream().findFirst();
    }

    long insert(AdminActivityInput input) {
        var keyHolder = new GeneratedKeyHolder();
        jdbc.getJdbcOperations().update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO activities (
                        title, college, category, image_url, start_at, end_at, location,
                        description, organizer, registration_deadline, capacity, publication_status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT')
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, input.title());
            statement.setString(2, input.college());
            statement.setString(3, input.category());
            statement.setString(4, input.imageUrl());
            statement.setObject(5, input.startAt());
            statement.setObject(6, input.endAt());
            statement.setString(7, input.location());
            statement.setString(8, input.description());
            statement.setString(9, input.organizer());
            if (input.registrationDeadline() == null) {
                statement.setNull(10, Types.TIMESTAMP);
            } else {
                statement.setObject(10, input.registrationDeadline());
            }
            if (input.capacity() == null) {
                statement.setNull(11, Types.BIGINT);
            } else {
                statement.setLong(11, input.capacity());
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("MySQL did not return the new activity ID");
        }
        return key.longValue();
    }

    boolean lock(long activityId) {
        return !jdbc.queryForList("SELECT id FROM activities WHERE id = :activityId FOR UPDATE",
                Map.of("activityId", activityId), Long.class).isEmpty();
    }

    long registrationCount(long activityId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_activity WHERE activity_id = :activityId
                """, Map.of("activityId", activityId), Long.class);
        return count == null ? 0 : count;
    }

    void update(long activityId, AdminActivityInput input) {
        jdbc.update("""
                UPDATE activities
                SET title = :title,
                    college = :college,
                    category = :category,
                    image_url = :imageUrl,
                    start_at = :startAt,
                    end_at = :endAt,
                    location = :location,
                    description = :description,
                    organizer = :organizer,
                    registration_deadline = :registrationDeadline,
                    capacity = :capacity
                WHERE id = :activityId
                """, new MapSqlParameterSource()
                .addValue("activityId", activityId)
                .addValue("title", input.title())
                .addValue("college", input.college())
                .addValue("category", input.category())
                .addValue("imageUrl", input.imageUrl())
                .addValue("startAt", input.startAt())
                .addValue("endAt", input.endAt())
                .addValue("location", input.location())
                .addValue("description", input.description())
                .addValue("organizer", input.organizer())
                .addValue("registrationDeadline", input.registrationDeadline(), Types.TIMESTAMP)
                .addValue("capacity", input.capacity(), Types.BIGINT));
    }

    void updatePublicationStatus(long activityId, AdminActivity.PublicationStatus status) {
        jdbc.update("""
                UPDATE activities SET publication_status = :status WHERE id = :activityId
                """, Map.of("activityId", activityId, "status", status.name()));
    }

    private static void addContainsFilter(List<String> predicates, MapSqlParameterSource parameters,
                                          String value, String name, String predicate) {
        if (!value.isEmpty()) {
            String literal = value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
            predicates.add(predicate);
            parameters.addValue(name, "%" + literal + "%");
        }
    }

    private static void addEqualsFilter(List<String> predicates, MapSqlParameterSource parameters,
                                        String value, String name, String predicate) {
        if (!value.isEmpty()) {
            predicates.add(predicate);
            parameters.addValue(name, value);
        }
    }

    private static AdminActivity map(ResultSet row) throws SQLException {
        return new AdminActivity(
                row.getLong("id"),
                row.getString("title"),
                row.getString("college"),
                row.getString("category"),
                row.getString("image_url"),
                readUtc(row, "start_at"),
                readUtc(row, "end_at"),
                row.getString("location"),
                row.getString("description"),
                row.getString("organizer"),
                readNullableUtc(row, "registration_deadline"),
                row.getObject("capacity", Long.class),
                AdminActivity.PublicationStatus.valueOf(row.getString("publication_status")),
                row.getLong("registration_count"));
    }

    private static Instant readUtc(ResultSet row, String column) throws SQLException {
        return row.getObject(column, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }

    private static Instant readNullableUtc(ResultSet row, String column) throws SQLException {
        LocalDateTime value = row.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
