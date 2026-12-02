package com.agri.common;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

public final class EntityLookup {
    private EntityLookup() {}

    public static <T> T require(BaseMapper<T> mapper, long id, String resource, boolean lock) {
        var entity = lock
                ? mapper.selectOne(new QueryWrapper<T>().eq("id", id).last("FOR UPDATE"))
                : mapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound(resource);
        }
        return entity;
    }
}
