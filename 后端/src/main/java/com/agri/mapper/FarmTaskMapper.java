package com.agri.mapper;

import com.agri.service.AgricultureService.TaskStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FarmTaskMapper {
    @Select("""
            SELECT plot_id,status,assignee_id,actual_start,work_hours,result,cancel_reason
            FROM agri_task WHERE id=#{id} FOR UPDATE
            """)
    State lock(long id);

    record State(long plotId, TaskStatus status, Long assigneeId, LocalDateTime actualStart,
                 BigDecimal workHours, String result, String cancelReason) {}
}
