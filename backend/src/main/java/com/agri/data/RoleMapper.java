package com.agri.data;

import com.agri.data.Tables.Role;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RoleMapper extends BaseMapper<Role> {
    @Select("SELECT id FROM sys_role ORDER BY id FOR UPDATE")
    List<Long> lockCatalog();

    @Select("SELECT permission_code FROM sys_role_permission WHERE role_id = #{id} ORDER BY permission_code")
    List<String> permissions(long id);

    @Delete("DELETE FROM sys_role_permission WHERE role_id = #{id}")
    void deletePermissions(long id);

    @Insert("INSERT INTO sys_role_permission(role_id, permission_code) VALUES (#{id}, #{code})")
    void grant(@Param("id") long id, @Param("code") String code);
}
