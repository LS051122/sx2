package com.agri.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.function.Function;

public record Paging(@Min(1) Integer pageNum, @Min(1) @Max(100) Integer pageSize,
                     @Size(max = 100) String keyword) {
    public Paging {
        pageNum = pageNum == null ? 1 : pageNum;
        pageSize = pageSize == null ? 10 : pageSize;
    }

    public <T> Page<T> page() {
        return new Page<>(pageNum, pageSize);
    }

    public boolean hasKeyword() {
        return keyword != null && !keyword.isBlank();
    }

    public record PageResult<T>(List<T> records, long total, long current, long size) {
        public static <T> PageResult<T> from(IPage<T> page) {
            return map(page, Function.identity());
        }

        public static <T, R> PageResult<R> map(IPage<T> page, Function<T, R> mapper) {
            return new PageResult<>(page.getRecords().stream().map(mapper).toList(),
                    page.getTotal(), page.getCurrent(), page.getSize());
        }
    }
}
