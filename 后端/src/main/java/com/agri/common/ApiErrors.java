package com.agri.common;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.ErrorResponse;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse<Void>> api(ApiException ex) {
        return ResponseEntity.status(ex.status()).body(ApiResponse.failure(ex.status().value(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> validation(MethodArgumentNotValidException ex) {
        String field = ex.getBindingResult().getFieldErrors().stream().findFirst()
                .map(error -> error.getField()).orElse("请求");
        return api(ApiException.invalid(field + " 参数不合法"));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, ConstraintViolationException.class, TypeMismatchException.class})
    ResponseEntity<ApiResponse<Void>> invalid() {
        return api(ApiException.invalid("请求参数格式错误"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> integrity() {
        return api(ApiException.conflict("数据重复或存在业务引用"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> other(Exception ex) {
        if (ex instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(error.getStatusCode())
                    .body(ApiResponse.failure(error.getStatusCode().value(), "请求无法处理"));
        }
        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
        LOG.error("API request failed: {} ({})", ex.getClass().getName(), cause.getClass().getName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.failure(500, "系统内部错误"));
    }
}
