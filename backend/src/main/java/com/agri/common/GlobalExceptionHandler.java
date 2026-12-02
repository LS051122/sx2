package com.agri.common;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BizException.class)
    ResponseEntity<Result<Void>> business(BizException error) {
        return response(error.getCode(), error.getMessage());
    }

    @ExceptionHandler(BindException.class)
    ResponseEntity<Result<Void>> binding(BindException error) {
        var field = error.getFieldError();
        return response(400, field == null ? "请求参数无效" : field.getField() + " " + field.getDefaultMessage());
    }

    @ExceptionHandler({HandlerMethodValidationException.class, ConstraintViolationException.class,
            MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            ServletRequestBindingException.class})
    ResponseEntity<Result<Void>> invalid(Exception error) {
        return response(400, "请求缺少必要参数或参数格式不正确");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Result<Void>> missing(NoResourceFoundException error) {
        return response(404, "接口不存在");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<Result<Void>> unsupportedMethod(HttpRequestMethodNotSupportedException error) {
        return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                .body(Result.fail(error.getStatusCode().value(), "接口不支持该请求方法"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Result<Void>> unsupportedMediaType(HttpMediaTypeNotSupportedException error) {
        return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                .body(Result.fail(error.getStatusCode().value(), "接口不支持该请求媒体类型"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Result<Void>> integrity(DataIntegrityViolationException error) {
        return response(409, "数据重复、仍被引用或关联记录已变更");
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessException.class})
    ResponseEntity<Result<Void>> unavailable(Exception error) {
        log.warn("数据库暂时不可用: {}", error.getClass().getSimpleName());
        return response(503, "数据服务暂时不可用，请重试");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Result<Void>> unexpected(Exception error) {
        log.error("请求处理失败: {}", error.getClass().getName());
        return response(500, "系统繁忙，请稍后重试");
    }

    private ResponseEntity<Result<Void>> response(int code, String message) {
        return ResponseEntity.status(code).body(Result.fail(code, message));
    }
}
