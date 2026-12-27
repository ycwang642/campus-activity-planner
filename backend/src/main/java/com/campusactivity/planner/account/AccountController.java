package com.campusactivity.planner.account;

import com.campusactivity.planner.api.ApiException;
import com.campusactivity.planner.api.ApiRequest;
import com.campusactivity.planner.api.PublicApi;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
class AccountController {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,32}");

    private final AccountService accounts;
    private final AccountSession sessions;
    private final ApiRequest input;

    AccountController(AccountService accounts, AccountSession sessions, ApiRequest input) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.input = input;
    }

    @PublicApi
    @GetMapping("/api/auth/csrf")
    Map<String, String> csrf(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return Map.of("token", sessions.csrfToken(request));
    }

    @PublicApi
    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountService.Profile register(HttpServletRequest request) {
        var body = input.body(request, "username", "password", "displayName");
        ApiRequest.query(request);
        return accounts.register(username(body), password(body), displayName(body));
    }

    @PublicApi
    @PostMapping("/api/auth/login")
    AccountService.Profile login(HttpServletRequest request) {
        var body = input.body(request, "username", "password");
        ApiRequest.query(request);
        var profile = accounts.authenticate(username(body), password(body));
        sessions.login(request, profile.id(), profile.role());
        return profile;
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        sessions.logout(request);
    }

    @GetMapping("/api/me/profile")
    AccountService.Profile profile(HttpServletRequest request) {
        ApiRequest.noBody(request);
        ApiRequest.query(request);
        return accounts.profile(ApiRequest.userId(request));
    }

    @PutMapping("/api/me/profile")
    AccountService.Profile saveProfile(HttpServletRequest request) {
        var body = input.body(request, "displayName", "bio");
        ApiRequest.query(request);
        return accounts.saveProfile(ApiRequest.userId(request), displayName(body), bio(body));
    }

    private static String username(ObjectNode body) {
        String value = ApiRequest.requireString(body, "username").strip();
        if (!USERNAME.matcher(value).matches()) {
            throw ApiException.invalid("username", "账号须为 3～32 个英文字母、数字或下划线。");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private static String password(ObjectNode body) {
        String value = ApiRequest.requireString(body, "password");
        validateLength(value, "password", 8, 64, "密码须为 8～64 个字符。");
        return value;
    }

    private static String displayName(ObjectNode body) {
        String value = ApiRequest.requireString(body, "displayName").strip();
        validateLength(value, "displayName", 1, 50, "昵称须为 1～50 个字符。");
        return value;
    }

    private static String bio(ObjectNode body) {
        JsonNode field = body.get("bio");
        if (field == null) {
            throw ApiException.invalid("bio", "请提供个人简介，清空时可以传 null。");
        }
        if (field.isNull()) {
            return null;
        }
        String value = ApiRequest.requireString(body, "bio").strip();
        validateLength(value, "bio", 0, 200, "个人简介不能超过 200 个字符。");
        return value.isEmpty() ? null : value;
    }

    private static void validateLength(String value, String field, int min, int max, String message) {
        int length = value.codePointCount(0, value.length());
        if (length < min || length > max) {
            throw ApiException.invalid(field, message);
        }
        if (value.codePoints().anyMatch(point -> point >= Character.MIN_SURROGATE
                && point <= Character.MAX_SURROGATE)) {
            throw ApiException.invalid(field, "请提供有效的 Unicode 文本。");
        }
    }
}
