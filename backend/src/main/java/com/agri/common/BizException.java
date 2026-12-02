package com.agri.common;

import lombok.Getter;

@Getter
public class BizException extends RuntimeException {
    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static BizException badRequest(String message) {
        return new BizException(400, message);
    }

    public static BizException forbidden() {
        return new BizException(403, "无权执行此操作");
    }

    public static BizException notFound(String resource) {
        return new BizException(404, resource + "不存在");
    }

    public static BizException conflict(String message) {
        return new BizException(409, message);
    }
}
