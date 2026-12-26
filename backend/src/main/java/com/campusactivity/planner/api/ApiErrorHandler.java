package com.campusactivity.planner.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiErrorHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiErrorHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiException.ErrorBody> apiError(ApiException error) {
        return ResponseEntity.status(error.status()).body(error.body());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiException.ErrorBody> unexpectedError(Exception error) {
        LOGGER.error("处理请求失败", error);
        return apiError(new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务暂时不可用，请稍后重试。"));
    }
}
