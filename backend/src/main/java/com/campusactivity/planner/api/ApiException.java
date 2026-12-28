package com.campusactivity.planner.api;

import java.util.List;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final ErrorBody body;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of());
    }

    public ApiException(HttpStatus status, String code, String message, Object details) {
        super(message);
        this.status = status;
        this.body = new ErrorBody(code, message, List.of(), details);
    }

    private ApiException(HttpStatus status, String code, String message, List<FieldError> fieldErrors) {
        super(message);
        this.status = status;
        this.body = new ErrorBody(code, message, fieldErrors, null);
    }

    public static ApiException invalid(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "请检查请求参数。",
                List.of(new FieldError(field, message)));
    }

    HttpStatus status() {
        return status;
    }

    ErrorBody body() {
        return body;
    }

    record ErrorBody(String code, String message, List<FieldError> fieldErrors, Object details) {
    }

    record FieldError(String field, String message) {
    }
}
