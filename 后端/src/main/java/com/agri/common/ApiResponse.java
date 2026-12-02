package com.agri.common;

public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(200, "success", data);
    }

    public static ApiResponse<Void> unavailable() {
        return new ApiResponse<>(503, "数据库暂不可用", null);
    }
}
