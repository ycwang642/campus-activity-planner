package com.campusactivity.planner.account;

import com.campusactivity.planner.api.ApiException;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

@Service
class AccountService {
    private static final String PASSWORD_ENCODING = "pbkdf2@SpringSecurity_v5_8";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(PASSWORD_ENCODING,
            Map.of(PASSWORD_ENCODING, Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()));
    private final String unknownAccountHash = passwordEncoder.encode(UUID.randomUUID().toString());

    AccountService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Profile register(String username, String password, String displayName) {
        var keyHolder = new GeneratedKeyHolder();
        String passwordHash = passwordEncoder.encode(password);
        try {
            jdbc.update(connection -> {
                var insert = connection.prepareStatement(
                        "INSERT INTO users (username, password_hash, display_name, role) VALUES (?, ?, ?, 'STUDENT')",
                        Statement.RETURN_GENERATED_KEYS);
                insert.setString(1, username);
                insert.setString(2, passwordHash);
                insert.setString(3, displayName);
                return insert;
            }, keyHolder);
        } catch (DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "该账号已注册。");
        }
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("MySQL did not return the new user ID");
        }
        return new Profile(id.longValue(), username, displayName, null, "STUDENT");
    }

    Profile authenticate(String username, String password) {
        var credentials = jdbc.query("""
                SELECT id, username, display_name, bio, role, password_hash
                FROM users WHERE username = ?
                """, (row, index) -> new Credentials(readProfile(row, index), row.getString("password_hash")),
                username).stream().findFirst();

        // Run the same password verification when the username is absent.
        String hash = credentials.map(Credentials::passwordHash).orElse(unknownAccountHash);
        boolean matches = passwordEncoder.matches(password, hash);
        if (!matches || credentials.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "账号或密码不正确。");
        }
        return credentials.get().profile();
    }

    Profile profile(long userId) {
        return jdbc.query("SELECT id, username, display_name, bio, role FROM users WHERE id = ?",
                AccountService::readProfile, userId).stream().findFirst()
                .orElseThrow(AccountSession::authenticationRequired);
    }

    @Transactional
    public Profile saveProfile(long userId, String displayName, String bio) {
        jdbc.update("UPDATE users SET display_name = ?, bio = ? WHERE id = ?", displayName, bio, userId);
        return profile(userId);
    }

    private static Profile readProfile(ResultSet row, int index) throws SQLException {
        return new Profile(row.getLong("id"), row.getString("username"),
                row.getString("display_name"), row.getString("bio"), row.getString("role"));
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    record Profile(long id, String username, String displayName, String bio, String role) {
    }

    private record Credentials(Profile profile, String passwordHash) {
    }
}
