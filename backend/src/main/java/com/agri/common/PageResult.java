package com.agri.common;

import java.util.List;

public record PageResult<T>(List<T> records, long total, int current, int size) {
    public record Request(int pageNum, int pageSize, String keyword) {
        public Request {
            if (pageNum < 1 || pageSize < 1 || pageSize > 100 || (keyword != null && keyword.length() > 100)) {
                throw ApiException.invalid("页码、页容量或关键词不合法");
            }
        }

        public long offset() {
            return ((long) pageNum - 1) * pageSize;
        }

        public String pattern() {
            if (keyword == null) {
                return "%";
            }
            return "%" + keyword.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        }
    }
}
