package com.agri.controller;

import com.agri.common.PageResult;

public record PageQuery(Integer pageNum, Integer pageSize, String keyword) {
    public PageResult.Request request() {
        return new PageResult.Request(pageNum == null ? 1 : pageNum, pageSize == null ? 10 : pageSize, keyword);
    }
}
