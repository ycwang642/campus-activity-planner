package com.campusactivity.planner.admin;

import com.campusactivity.planner.api.ApiException;
import com.campusactivity.planner.api.ApiRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigInteger;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Pattern;

final class AdminActivityRules {
    private static final Pattern UTC_SECONDS = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z");
    private static final BigInteger MAX_UNSIGNED_INT = BigInteger.valueOf(4_294_967_295L);

    private AdminActivityRules() {
    }

    static AdminActivityInput activityInput(ObjectNode body) {
        var input = new AdminActivityInput(
                requiredText(body, "title", 1, 100),
                requiredTrimmed(body, "college", 1, 100),
                requiredTrimmed(body, "category", 1, 32),
                requiredImageUrl(body),
                requiredUtc(body, "startAt"),
                requiredUtc(body, "endAt"),
                requiredText(body, "location", 1, 100),
                requiredDescription(body),
                requiredText(body, "organizer", 1, 100),
                nullableUtc(body, "registrationDeadline"),
                nullableCapacity(body, "capacity"));
        if (!input.endAt().isAfter(input.startAt())) {
            throw ApiException.invalid("endAt", "结束时间必须晚于开始时间。");
        }
        if (input.registrationDeadline() != null && input.registrationDeadline().isAfter(input.startAt())) {
            throw ApiException.invalid("registrationDeadline", "报名截止时间不能晚于开始时间。");
        }
        return input;
    }

    static AdminActivity.PublicationStatus publicationStatus(ObjectNode body) {
        String value = ApiRequest.requireString(body, "publicationStatus");
        try {
            return AdminActivity.PublicationStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw ApiException.invalid("publicationStatus", "发布状态必须是 DRAFT、PUBLISHED 或 UNPUBLISHED。");
        }
    }

    static String queryText(Map<String, String> parameters, String name, int maxLength) {
        String value = parameters.getOrDefault(name, "").strip();
        validateText(value, name, 0, maxLength);
        return value;
    }

    static LocalDateTime optionalQueryUtc(Map<String, String> parameters, String name) {
        if (!parameters.containsKey(name)) {
            return null;
        }
        String value = parameters.get(name);
        if (value.isEmpty()) {
            throw ApiException.invalid(name, "必须提供秒精度的 UTC 时间。");
        }
        return parseUtc(value, name);
    }

    static AdminActivity.PublicationStatus optionalPublicationStatus(Map<String, String> parameters) {
        if (!parameters.containsKey("publicationStatus")) {
            return null;
        }
        String value = parameters.get("publicationStatus");
        if (value.isEmpty()) {
            throw ApiException.invalid("publicationStatus", "发布状态不能为空。");
        }
        try {
            return AdminActivity.PublicationStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw ApiException.invalid("publicationStatus", "发布状态无效。");
        }
    }

    private static String requiredTrimmed(ObjectNode body, String field, int minLength, int maxLength) {
        String value = ApiRequest.requireString(body, field).strip();
        validateText(value, field, minLength, maxLength);
        return value;
    }

    private static String requiredText(ObjectNode body, String field, int minLength, int maxLength) {
        String value = ApiRequest.requireString(body, field);
        validateText(value, field, minLength, maxLength);
        return value;
    }

    private static String requiredDescription(ObjectNode body) {
        String value = ApiRequest.requireString(body, "description");
        validateUnicode(value, "description");
        if (value.getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw ApiException.invalid("description", "活动简介的 UTF-8 编码不能超过 65535 字节。");
        }
        return value;
    }

    private static String requiredImageUrl(ObjectNode body) {
        String value = ApiRequest.requireString(body, "imageUrl");
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > 255) {
            throw ApiException.invalid("imageUrl", "图片地址长度须为 1～255 个字符。");
        }
        validateUnicode(value, "imageUrl");
        if (value.codePoints().anyMatch(point -> point < 0x21 || point > 0x7e || point == '\\')) {
            throw ApiException.invalid("imageUrl", "图片地址只能包含可见 ASCII 字符，不能包含反斜杠。");
        }
        try {
            URI uri = new URI(value);
            if (value.startsWith("/") && !value.startsWith("//") && !uri.isAbsolute()) {
                return value;
            }
            String scheme = uri.getScheme();
            if (scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && uri.getHost() != null) {
                return value;
            }
        } catch (URISyntaxException exception) {
            // Fall through to the common validation error.
        }
        throw ApiException.invalid("imageUrl", "图片地址须为站点根相对路径或带有效主机的 HTTP(S) 地址。");
    }

    private static Long nullableCapacity(ObjectNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null) {
            throw ApiException.invalid(field, "必须提供该字段，不能省略。");
        }
        if (value.isNull()) {
            return null;
        }
        if (!value.isIntegralNumber()) {
            throw ApiException.invalid(field, "名额必须是整数或 null。");
        }
        BigInteger number = value.bigIntegerValue();
        if (number.compareTo(BigInteger.ONE) < 0 || number.compareTo(MAX_UNSIGNED_INT) > 0) {
            throw ApiException.invalid(field, "名额须为 1～4294967295 的整数。");
        }
        return number.longValue();
    }

    private static LocalDateTime requiredUtc(ObjectNode body, String field) {
        return parseUtc(ApiRequest.requireString(body, field), field);
    }

    private static LocalDateTime nullableUtc(ObjectNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null) {
            throw ApiException.invalid(field, "必须提供该字段，不能省略。");
        }
        if (value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw ApiException.invalid(field, "时间必须是秒精度的 UTC 字符串或 null。");
        }
        return parseUtc(value.stringValue(), field);
    }

    private static LocalDateTime parseUtc(String value, String field) {
        if (!UTC_SECONDS.matcher(value).matches()) {
            throw ApiException.invalid(field, "时间须使用 YYYY-MM-DDTHH:mm:ssZ 格式。");
        }
        try {
            LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.parse(value), ZoneOffset.UTC);
            if (dateTime.getYear() < 1000 || dateTime.getYear() > 9999) {
                throw ApiException.invalid(field, "年份须在 1000～9999 范围内。");
            }
            return dateTime;
        } catch (DateTimeParseException exception) {
            throw ApiException.invalid(field, "时间不是有效的 UTC 日期时间。");
        }
    }

    private static void validateText(String value, String field, int minLength, int maxLength) {
        validateUnicode(value, field);
        int length = value.codePointCount(0, value.length());
        if (length < minLength || length > maxLength) {
            throw ApiException.invalid(field, "长度须为 " + minLength + "～" + maxLength + " 个字符。");
        }
    }

    private static void validateUnicode(String value, String field) {
        if (value.codePoints().anyMatch(point -> point >= Character.MIN_SURROGATE
                && point <= Character.MAX_SURROGATE)) {
            throw ApiException.invalid(field, "请提供有效的 Unicode 文本。");
        }
    }
}
