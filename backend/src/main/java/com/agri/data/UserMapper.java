package com.agri.data;

import com.agri.data.Tables.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {
    @Select("SELECT plot_id FROM sys_user_plot WHERE user_id = #{id} ORDER BY plot_id")
    List<Long> plots(long id);

    @Delete("DELETE FROM sys_user_plot WHERE user_id = #{id}")
    void deletePlots(long id);

    @Insert("INSERT INTO sys_user_plot(user_id, plot_id) VALUES (#{id}, #{plotId})")
    void grantPlot(@Param("id") long id, @Param("plotId") long plotId);

    @Select("SELECT COUNT(*) FROM sys_user u JOIN sys_role r ON r.id = u.role_id WHERE r.code = 'ADMIN' AND u.enabled = TRUE")
    long countEnabledAdmins();

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                WHERE u.id = #{id} AND u.enabled = TRUE AND r.code = 'FARMER'
            )
            """)
    boolean isEnabledFarmer(long id);
}
