package com.agri.data;

import com.agri.data.Tables.Device;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DeviceMapper extends BaseMapper<Device> {
    @Select("""
            SELECT d.id FROM device d
            WHERE d.last_seen_at < #{cutoff} AND NOT EXISTS (
                SELECT 1 FROM alert a
                WHERE a.device_id = d.id AND a.type = 'DEVICE_OFFLINE' AND a.recovered_at IS NULL
            )
            ORDER BY d.id LIMIT 100
            """)
    List<Long> missingHeartbeats(LocalDateTime cutoff);
}
