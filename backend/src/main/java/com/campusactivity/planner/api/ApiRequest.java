package com.campusactivity.planner.api;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.net.URLDecoder;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class ApiRequest {
    static final String USER_ID_ATTRIBUTE = ApiRequest.class.getName() + ".userId";
    private static final long MAX_ACTIVITY_ID = 4_294_967_295L;
    private static final Pattern DECIMAL = Pattern.compile("[0-9]+");
    private final ObjectReader json;

    ApiRequest(JsonMapper mapper) {
        this.json = mapper.rebuild()
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build()
                .readerFor(JsonNode.class);
    }

    public static long userId(HttpServletRequest request) {
        if (request.getAttribute(USER_ID_ATTRIBUTE) instanceof Long id) {
            return id;
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录。");
    }

    public static long activityId(String value) {
        if (value != null && DECIMAL.matcher(value).matches()) {
            try {
                long id = Long.parseLong(value);
                if (id > 0 && id <= MAX_ACTIVITY_ID) {
                    return id;
                }
            } catch (NumberFormatException outOfRange) {
                // The decimal representation exceeds the supported range.
            }
        }
        throw ApiException.invalid("activityId", "活动 ID 须为 1～4294967295 的十进制整数。");
    }

    public static Map<String, String> query(HttpServletRequest request, String... fields) {
        String query = request.getQueryString();
        if (query == null || query.isEmpty()) {
            return Map.of();
        }
        Set<String> allowed = Set.of(fields);
        Map<String, String> values = new LinkedHashMap<>();
        for (String parameter : query.split("&")) {
            if (parameter.isEmpty()) {
                continue;
            }
            int separator = parameter.indexOf('=');
            String name = decodeQueryPart(separator < 0 ? parameter : parameter.substring(0, separator), "query");
            if (!allowed.contains(name)) {
                throw ApiException.invalid(name.isEmpty() ? "query" : name, "不支持此查询参数。");
            }
            if (values.containsKey(name)) {
                throw ApiException.invalid(name, "查询参数只能出现一次。");
            }
            String value = separator < 0 ? "" : parameter.substring(separator + 1);
            values.put(name, decodeQueryPart(value, name));
        }
        return values;
    }

    public ObjectNode body(HttpServletRequest request, String... fields) {
        ObjectNode object;
        try (var input = new PushbackInputStream(request.getInputStream())) {
            int firstByte = input.read();
            if (firstByte == -1) {
                throw ApiException.invalid("body", "请提供 JSON 对象。");
            }
            requireJsonMediaType(request.getContentType());
            input.unread(firstByte);
            JsonNode parsed = json.readValue(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder()));
            if (!(parsed instanceof ObjectNode parsedObject)) {
                throw ApiException.invalid("body", "请求正文须为 JSON 对象。");
            }
            object = parsedObject;
        } catch (IOException | JacksonException malformed) {
            throw ApiException.invalid("body", "请求正文须为合法的 UTF-8 JSON 对象，字段不能重复。");
        }
        Set<String> allowed = Set.of(fields);
        for (String name : object.propertyNames()) {
            if (!allowed.contains(name)) {
                throw ApiException.invalid(name, "不支持此字段。");
            }
        }
        return object;
    }

    public static String requireString(ObjectNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || !value.isString()) {
            throw ApiException.invalid(field, "请提供字符串。");
        }
        return value.stringValue();
    }

    public static void noBody(HttpServletRequest request) {
        try (var input = request.getInputStream()) {
            if (input.read() != -1) {
                throw ApiException.invalid("body", "此接口不接受请求正文。");
            }
        } catch (IOException malformed) {
            throw ApiException.invalid("body", "无法读取请求正文。");
        }
    }

    private static String decodeQueryPart(String value, String field) {
        try {
            // Preserve percent-decoded bytes so the UTF-8 decoder can reject malformed sequences.
            String decodedBytes = URLDecoder.decode(value, StandardCharsets.ISO_8859_1);
            return StandardCharsets.UTF_8.newDecoder()
                    .decode(StandardCharsets.ISO_8859_1.newEncoder().encode(CharBuffer.wrap(decodedBytes)))
                    .toString();
        } catch (CharacterCodingException | IllegalArgumentException malformed) {
            throw ApiException.invalid(field, "查询参数须使用 UTF-8 URL 编码。");
        }
    }

    private static void requireJsonMediaType(String contentType) {
        if (contentType != null) {
            try {
                MediaType type = MediaType.parseMediaType(contentType);
                if (MediaType.APPLICATION_JSON.equalsTypeAndSubtype(type)
                        && (type.getCharset() == null || StandardCharsets.UTF_8.equals(type.getCharset()))) {
                    return;
                }
            } catch (IllegalArgumentException malformed) {
                // An invalid media type or an unknown charset is unsupported.
            }
        }
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "请使用 application/json 和 UTF-8 编码提交请求。");
    }
}
